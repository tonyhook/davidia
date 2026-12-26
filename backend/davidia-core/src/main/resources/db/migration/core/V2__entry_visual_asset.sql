CREATE TABLE entry_visual_asset (
    entry_id BIGINT NOT NULL,
    kind VARCHAR(32) NOT NULL,
    digest CHAR(64) NOT NULL,
    content_length INT NOT NULL,
    content MEDIUMBLOB NOT NULL,
    PRIMARY KEY (entry_id, kind),
    CONSTRAINT fk_visual_asset_entry FOREIGN KEY (entry_id) REFERENCES platform_entry (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
