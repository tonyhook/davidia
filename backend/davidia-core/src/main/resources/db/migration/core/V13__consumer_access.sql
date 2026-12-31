CREATE TABLE consumer_change (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    tenant_id BIGINT NOT NULL,
    -- Plugin lifecycle notifications can run without a signed-in administrator.
    actor_id BIGINT NULL,
    changed_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    operation VARCHAR(32) NOT NULL,
    detail TEXT NOT NULL,
    INDEX (tenant_id, id),
    FOREIGN KEY (tenant_id) REFERENCES tenant_info(id)
);

CREATE TABLE consumer_subject (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    tenant_id BIGINT NOT NULL,
    identity_scope VARCHAR(16) NOT NULL,
    subject_key VARCHAR(128) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    enabled BOOLEAN NOT NULL,
    UNIQUE (tenant_id, identity_scope, subject_key),
    UNIQUE (tenant_id, id),
    FOREIGN KEY (tenant_id) REFERENCES tenant_info(id)
);

CREATE TABLE consumer_role (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    tenant_id BIGINT NOT NULL,
    name VARCHAR(128) NOT NULL,
    UNIQUE (tenant_id, name),
    UNIQUE (tenant_id, id),
    FOREIGN KEY (tenant_id) REFERENCES tenant_info(id)
);

CREATE TABLE consumer_group (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    tenant_id BIGINT NOT NULL,
    name VARCHAR(128) NOT NULL,
    UNIQUE (tenant_id, name),
    UNIQUE (tenant_id, id),
    FOREIGN KEY (tenant_id) REFERENCES tenant_info(id)
);

CREATE TABLE consumer_subject_permission (
    tenant_id BIGINT NOT NULL,
    subject_id BIGINT NOT NULL,
    permission_key VARCHAR(255) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    PRIMARY KEY (tenant_id, subject_id, permission_key),
    FOREIGN KEY (tenant_id, subject_id) REFERENCES consumer_subject(tenant_id, id) ON DELETE CASCADE
);

CREATE TABLE consumer_role_permission (
    tenant_id BIGINT NOT NULL,
    role_id BIGINT NOT NULL,
    permission_key VARCHAR(255) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    PRIMARY KEY (tenant_id, role_id, permission_key),
    FOREIGN KEY (tenant_id, role_id) REFERENCES consumer_role(tenant_id, id) ON DELETE CASCADE
);

CREATE TABLE consumer_group_permission (
    tenant_id BIGINT NOT NULL,
    group_id BIGINT NOT NULL,
    permission_key VARCHAR(255) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    PRIMARY KEY (tenant_id, group_id, permission_key),
    FOREIGN KEY (tenant_id, group_id) REFERENCES consumer_group(tenant_id, id) ON DELETE CASCADE
);

CREATE TABLE consumer_role_subject (
    tenant_id BIGINT NOT NULL,
    role_id BIGINT NOT NULL,
    subject_id BIGINT NOT NULL,
    PRIMARY KEY (tenant_id, role_id, subject_id),
    FOREIGN KEY (tenant_id, subject_id) REFERENCES consumer_subject(tenant_id, id) ON DELETE CASCADE,
    FOREIGN KEY (tenant_id, role_id) REFERENCES consumer_role(tenant_id, id) ON DELETE CASCADE
);

CREATE TABLE consumer_role_group (
    tenant_id BIGINT NOT NULL,
    role_id BIGINT NOT NULL,
    group_id BIGINT NOT NULL,
    PRIMARY KEY (tenant_id, role_id, group_id),
    FOREIGN KEY (tenant_id, group_id) REFERENCES consumer_group(tenant_id, id) ON DELETE CASCADE,
    FOREIGN KEY (tenant_id, role_id) REFERENCES consumer_role(tenant_id, id) ON DELETE CASCADE
);

CREATE TABLE consumer_group_subject (
    tenant_id BIGINT NOT NULL,
    group_id BIGINT NOT NULL,
    subject_id BIGINT NOT NULL,
    PRIMARY KEY (tenant_id, group_id, subject_id),
    FOREIGN KEY (tenant_id, subject_id) REFERENCES consumer_subject(tenant_id, id) ON DELETE CASCADE,
    FOREIGN KEY (tenant_id, group_id) REFERENCES consumer_group(tenant_id, id) ON DELETE CASCADE
);
