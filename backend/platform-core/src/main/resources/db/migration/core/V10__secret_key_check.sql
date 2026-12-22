-- The first credential write pins the deployment key. Never store its raw bytes.
CREATE TABLE secret_key_check (
    id INT NOT NULL,
    fingerprint BINARY(32),
    PRIMARY KEY (id),
    CONSTRAINT chk_single_key CHECK (id = 1)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

INSERT INTO secret_key_check (id) VALUES (1);
