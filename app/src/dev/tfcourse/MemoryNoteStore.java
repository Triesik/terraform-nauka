package dev.tfcourse;

import dev.tfcourse.App.Note;
import dev.tfcourse.App.NoteStore;

import java.time.Instant;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicLong;

final class MemoryNoteStore implements NoteStore {

    private final List<Note> notes = new CopyOnWriteArrayList<>();
    private final AtomicLong ids = new AtomicLong();

    @Override
    public String kind() {
        return "memory";
    }

    @Override
    public boolean healthy() {
        return true;
    }

    @Override
    public List<Note> all() {
        return List.copyOf(notes);
    }

    @Override
    public Note add(String text) {
        Note note = new Note(ids.incrementAndGet(), text, Instant.now());
        notes.add(note);
        return note;
    }
}
