ALTER TABLE iam_user
    ADD COLUMN username VARCHAR(64),
    ADD COLUMN password_hash VARCHAR(255),
    ADD UNIQUE KEY uk_iam_user_username (username);

INSERT INTO iam_user (username, is_super_admin) VALUES ('admin', TRUE);
