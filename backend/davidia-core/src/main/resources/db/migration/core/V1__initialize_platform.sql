CREATE TABLE biz_domain (
    id BIGINT NOT NULL AUTO_INCREMENT,
    plugin_slug VARCHAR(32) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    name VARCHAR(128) NOT NULL,
    description VARCHAR(512) NOT NULL DEFAULT '',
    enabled BOOLEAN NOT NULL DEFAULT TRUE,
    version BIGINT NOT NULL DEFAULT 0,
    session_version BIGINT NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    UNIQUE KEY uk_biz_plugin_slug (plugin_slug)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE iam_namespace (
    id BIGINT NOT NULL AUTO_INCREMENT,
    biz_id BIGINT,
    is_primary BOOLEAN NOT NULL DEFAULT FALSE,
    PRIMARY KEY (id),
    UNIQUE KEY uk_primary_namespace ((CASE WHEN is_primary THEN biz_id END)),
    CONSTRAINT chk_primary_business CHECK (NOT is_primary OR biz_id IS NOT NULL),
    CONSTRAINT fk_namespace_biz FOREIGN KEY (biz_id) REFERENCES biz_domain (id),
    -- MySQL permits multiple NULLs in a unique key. Only Core occupies this slot.
    UNIQUE KEY uk_namespace_core ((CASE WHEN biz_id IS NULL THEN 1 END))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE platform_entry (
    id BIGINT NOT NULL AUTO_INCREMENT,
    namespace_id BIGINT NOT NULL,
    -- Core uses the deployment's davidia.global-host.
    host VARCHAR(253),
    PRIMARY KEY (id),
    UNIQUE KEY uk_entry_namespace (namespace_id),
    UNIQUE KEY uk_entry_host (host),
    CONSTRAINT fk_entry_namespace FOREIGN KEY (namespace_id) REFERENCES iam_namespace (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE iam_user (
    id BIGINT NOT NULL AUTO_INCREMENT,
    username VARCHAR(64),
    password_hash VARCHAR(255),
    enabled BOOLEAN NOT NULL DEFAULT TRUE,
    version BIGINT NOT NULL DEFAULT 0,
    session_version BIGINT NOT NULL DEFAULT 0,
    namespace_id BIGINT NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_namespace_username (namespace_id, username),
    CONSTRAINT fk_user_namespace FOREIGN KEY (namespace_id) REFERENCES iam_namespace (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE platform_role_grant (
    user_id BIGINT NOT NULL,
    role_code VARCHAR(64) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    PRIMARY KEY (user_id, role_code),
    CONSTRAINT fk_grant_user FOREIGN KEY (user_id) REFERENCES iam_user (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

INSERT INTO iam_namespace (biz_id) VALUES (NULL);

INSERT INTO platform_entry (namespace_id)
SELECT id FROM iam_namespace WHERE biz_id IS NULL;

INSERT INTO iam_user (namespace_id, username)
SELECT id, 'admin' FROM iam_namespace WHERE biz_id IS NULL;

INSERT INTO platform_role_grant (user_id, role_code)
SELECT u.id, 'GLOBAL_ADMIN' FROM iam_user u
JOIN iam_namespace n ON n.id = u.namespace_id
WHERE n.biz_id IS NULL AND u.username = 'admin';
