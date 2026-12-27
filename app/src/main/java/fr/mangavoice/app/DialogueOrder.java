package fr.mangavoice.app;

import java.util.*;

/** A geometric fallback for Japanese reading order. Null boxes go last. */
final class DialogueOrder {
    static final class Block {
        final String text;
        final int x, y, height;
        Block(String text, int x, int y, int height) {
            this.text = text;
            this.x = x;
            this.y = y;
            this.height = height;
        }
    }

    static List<String> sort(List<Block> blocks) {
        blocks.sort(Comparator.comparingInt(b -> b.y));
        List<String> result = new ArrayList<>();
        int first = 0;
        while (first < blocks.size()) {
            Block anchor = blocks.get(first);
            int next = first + 1;
            // Bind each row to its first block. Comparing pairs by overlap is non-transitive.
            while (next < blocks.size()) {
                Block candidate = blocks.get(next);
                if ((long) candidate.y - anchor.y > Math.min(anchor.height, candidate.height) / 2) break;
                next++;
            }
            blocks.subList(first, next).sort(Comparator.comparingInt((Block b) -> b.x).reversed());
            for (int i = first; i < next; i++) {
                String text = blocks.get(i).text.trim().replace('\n', ' ');
                if (!text.isEmpty()) result.add(text);
            }
            first = next;
        }
        return result;
    }
}
