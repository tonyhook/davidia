package cc.tonyhook.davidia.notes;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;

@Entity
public class Note {
    @Id
    private Long id;
    private String title;

    protected Note() {
    }

    public Note(long id, String title) {
        this.id = id;
        this.title = title;
    }

    public String title() {
        return title;
    }
}
