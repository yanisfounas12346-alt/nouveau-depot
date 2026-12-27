package fr.mangavoice.app;

import android.app.ActivityManager;
import android.content.Context;
import android.os.Build;
import android.os.PowerManager;
import com.google.ai.edge.litertlm.Backend;
import com.google.ai.edge.litertlm.Conversation;
import com.google.ai.edge.litertlm.ConversationConfig;
import com.google.ai.edge.litertlm.Engine;
import com.google.ai.edge.litertlm.EngineConfig;
import com.google.ai.edge.litertlm.Message;
import com.google.ai.edge.litertlm.MessageCallback;
import java.io.File;
import java.util.Collections;
import java.util.EnumSet;
import java.util.Set;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

/** One native inference per process. UI cancellation never frees a running native handle. */
final class BakaTextEngine implements LocalAiEngine {
    private static final AtomicBoolean IN_USE = new AtomicBoolean();
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private final Context app;
    private final File model;
    private volatile boolean closed;
    private volatile Job current;

    BakaTextEngine(Context app) {
        this.app = app;
        model = new File(app.getNoBackupFilesDir(), ModelFile.NAME);
    }

    @Override public Set<Capability> capabilities() {
        return !closed && model.length() == ModelFile.BYTES ?
                EnumSet.of(Capability.TEXT, Capability.STREAMING) : Collections.emptySet();
    }

    static String prompt(Request request) {
        StringBuilder context = new StringBuilder();
        for (int i = request.history.size() - 1; i >= 0; i--) {
            Turn turn = request.history.get(i);
            String pair = "Question : " + turn.user + "\nRéponse : " + turn.assistant + "\n";
            if (pair.length() + context.length() + request.text.length() > 1150) break;
            context.insert(0, pair);
        }
        return "Réponds en français, brièvement. Si tu ignores la réponse, dis-le.\n"
                + context + "Question : " + request.text;
    }

    @Override public synchronized Cancellation generate(Request request, Listener listener) {
        Error failure = null;
        if (closed) failure = Error.CANCELLED;
        else if (request.image != null || request.text.length() > 1000) failure = Error.UNSUPPORTED;
        else if (model.length() != ModelFile.BYTES) failure = Error.MODEL_MISSING;
        else if (!IN_USE.compareAndSet(false, true)) failure = Error.BUSY;
        if (failure != null) {
            listener.onError(failure);
            return () -> {};
        }
        Job job = new Job(request, listener);
        current = job;
        worker.execute(job);
        return job;
    }

    private boolean hot() {
        return Build.VERSION.SDK_INT >= 29 && app.getSystemService(PowerManager.class)
                .getCurrentThermalStatus() >= PowerManager.THERMAL_STATUS_SEVERE;
    }

    private final class Job implements Cancellation, Runnable {
        final Request request;
        final Listener listener;
        final AtomicReference<Error> failure = new AtomicReference<>();

        Job(Request request, Listener listener) { this.request = request; this.listener = listener; }

        @Override public void cancel() { failure.compareAndSet(null, Error.CANCELLED); }

        @Override public void run() {
            try {
                ActivityManager.MemoryInfo info = new ActivityManager.MemoryInfo();
                app.getSystemService(ActivityManager.class).getMemoryInfo(info);
                if (hot()) failure.compareAndSet(null, Error.OVERHEATING);
                if (info.lowMemory || info.availMem < (3L << 30)) failure.compareAndSet(null, Error.LOW_MEMORY);
                if (failure.get() == null) infer();
            } catch (OutOfMemoryError oom) {
                failure.compareAndSet(null, Error.LOW_MEMORY);
            } catch (LinkageError unsupported) {
                failure.compareAndSet(null, Error.UNSUPPORTED);
            } catch (Exception e) {
                failure.compareAndSet(null, Error.FAILED);
            } finally {
                current = null;
                IN_USE.set(false);
                if (failure.get() == null) listener.onComplete();
                else listener.onError(failure.get());
            }
        }

        private void infer() throws InterruptedException {
            EngineConfig config = new EngineConfig(model.getAbsolutePath(), new Backend.CPU(2, null),
                    null, null, 1024, null, ":nocache");
            try (Engine engine = new Engine(config)) {
                engine.initialize();
                if (failure.get() != null) return;
                try (Conversation conversation = engine.createConversation(new ConversationConfig())) {
                    CountDownLatch end = new CountDownLatch(1);
                    conversation.sendMessageStream(prompt(request), new MessageCallback() {
                        @Override public void onMessage(Message part) {
                            if (failure.get() == null) listener.onChunk(part.getContents().toString());
                        }
                        @Override public void onDone() { end.countDown(); }
                        @Override public void onError(Throwable error) {
                            failure.compareAndSet(null, Error.FAILED);
                            end.countDown();
                        }
                    }, Collections.emptyMap(), null, null, null, 192);
                    long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(120);
                    while (!end.await(150, TimeUnit.MILLISECONDS)) {
                        if (hot()) failure.compareAndSet(null, Error.OVERHEATING);
                        if (System.nanoTime() > deadline) failure.compareAndSet(null, Error.FAILED);
                        if (failure.get() != null) {
                            conversation.cancelProcess();
                            end.await(10, TimeUnit.SECONDS);
                            break;
                        }
                    }
                }
            }
        }
    }

    @Override public synchronized void close() {
        closed = true;
        Job job = current;
        if (job != null) job.cancel();
        worker.shutdown();
    }
}
