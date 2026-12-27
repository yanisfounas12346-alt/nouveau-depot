package fr.mangavoice.app;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Executor;

/** Only completed model turns enter context. Commands, notes and failed attempts stay out. */
final class BakaConversation implements AutoCloseable {
    interface Output {
        void progress(String answer);
        void complete(String answer);
        void failure(LocalAiEngine.Error error);
    }

    private static final int MAX_TURNS = 4;
    private static final int MAX_ANSWER = 8192;
    private LocalAiEngine engine;
    private final Executor ui;
    private final List<LocalAiEngine.Turn> history = new ArrayList<>();
    private LocalAiEngine.Cancellation task;
    private int generation;

    BakaConversation(Executor ui) {
        this.ui = ui;
    }

    void attach(LocalAiEngine next) {
        detach();
        engine = next;
    }

    /** Release native model memory while retaining this Activity's temporary transcript. */
    void detach() {
        cancel();
        if (engine != null) engine.close();
        engine = null;
    }

    boolean available() {
        return engine != null && engine.capabilities().contains(LocalAiEngine.Capability.TEXT);
    }

    void ask(String question, Output output) {
        cancel();
        if (!available()) {
            output.failure(LocalAiEngine.Error.MODEL_MISSING);
            return;
        }
        int id = generation;
        StringBuilder answer = new StringBuilder();
        LocalAiEngine.Request request = new LocalAiEngine.Request(question, history, null);
        try {
            LocalAiEngine.Cancellation current = engine.generate(request, new LocalAiEngine.Listener() {
                @Override public void onChunk(String delta) {
                    ui.execute(() -> {
                        if (id != generation) return;
                        if (delta == null || delta.length() > MAX_ANSWER - answer.length()) {
                            cancel();
                            output.failure(LocalAiEngine.Error.FAILED);
                            return;
                        }
                        answer.append(delta);
                        output.progress(answer.toString());
                    });
                }

                @Override public void onComplete() {
                    ui.execute(() -> {
                        if (id != generation) return;
                        generation++;
                        task = null;
                        String value = answer.toString().trim();
                        if (value.isEmpty()) {
                            output.failure(LocalAiEngine.Error.FAILED);
                            return;
                        }
                        history.add(new LocalAiEngine.Turn(question, value));
                        if (history.size() > MAX_TURNS) history.remove(0);
                        output.complete(value);
                    });
                }

                @Override public void onError(LocalAiEngine.Error error) {
                    ui.execute(() -> {
                        if (id != generation) return;
                        generation++;
                        task = null;
                        output.failure(error);
                    });
                }
            });
            if (id == generation) task = current;
        } catch (RuntimeException e) {
            if (id == generation) {
                cancel();
                output.failure(LocalAiEngine.Error.FAILED);
            }
        }
    }

    void cancel() {
        generation++;
        LocalAiEngine.Cancellation previous = task;
        task = null;
        if (previous != null) previous.cancel();
    }

    void clear() {
        cancel();
        history.clear();
    }

    @Override public void close() {
        detach();
        history.clear();
    }
}
