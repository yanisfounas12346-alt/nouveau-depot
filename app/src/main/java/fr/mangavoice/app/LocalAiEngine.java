package fr.mangavoice.app;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/** Device-only inference. A request never authorizes tools, network access or persistence. */
public interface LocalAiEngine extends AutoCloseable {
    enum Capability { TEXT, VISION, STREAMING }
    enum Error { MODEL_MISSING, LOW_MEMORY, OFFLINE, CANCELLED, OVERHEATING, UNSUPPORTED, BUSY, FAILED }

    final class Turn {
        public final String user;
        public final String assistant;

        public Turn(String user, String assistant) {
            this.user = Objects.requireNonNull(user);
            this.assistant = Objects.requireNonNull(assistant);
        }
    }

    /** Optional encoded image. The engine must treat the image as read-only. */
    final class Request {
        public final String text;
        public final List<Turn> history;
        public final byte[] image;

        public Request(String text, List<Turn> history, byte[] image) {
            this.text = Objects.requireNonNull(text);
            this.history = Collections.unmodifiableList(new ArrayList<>(history));
            this.image = image;
        }
    }

    interface Listener {
        void onChunk(String delta);
        void onComplete();
        void onError(Error error);
    }

    interface Cancellation { void cancel(); }

    Set<Capability> capabilities();

    /** Return promptly. Emit deltas in order, then one completion or error, on any thread. */
    Cancellation generate(Request request, Listener listener);

    @Override void close();
}
