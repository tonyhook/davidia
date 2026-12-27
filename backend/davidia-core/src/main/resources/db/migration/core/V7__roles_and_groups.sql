CREATE TABLE iam_role (
    id BIGINT NOT NULL AUTO_INCREMENT,
    biz_id BIGINT,
    tenant_id BIGINT,
    name VARCHAR(128) NOT NULL,
    version BIGINT NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    CONSTRAINT chk_role_owner CHECK ((biz_id IS NULL) <> (tenant_id IS NULL)),
    UNIQUE KEY uk_role_biz_name (biz_id, name),
    UNIQUE KEY uk_role_tenant_name (tenant_id, name),
    CONSTRAINT fk_role_biz FOREIGN KEY (biz_id) REFERENCES biz_domain (id),
    CONSTRAINT fk_role_tenant FOREIGN KEY (tenant_id) REFERENCES tenant_info (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE iam_role_permission (
    role_id BIGINT NOT NULL,
    permission_key VARCHAR(255) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    PRIMARY KEY (role_id, permission_key),
    CONSTRAINT fk_role_permission FOREIGN KEY (role_id) REFERENCES iam_role (id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE iam_user_group (
    id BIGINT NOT NULL AUTO_INCREMENT,
    biz_id BIGINT,
    tenant_id BIGINT,
    name VARCHAR(128) NOT NULL,
    version BIGINT NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    CONSTRAINT chk_group_owner CHECK ((biz_id IS NULL) <> (tenant_id IS NULL)),
    UNIQUE KEY uk_group_biz_name (biz_id, name),
    UNIQUE KEY uk_group_tenant_name (tenant_id, name),
    CONSTRAINT fk_group_biz FOREIGN KEY (biz_id) REFERENCES biz_domain (id),
    CONSTRAINT fk_group_tenant FOREIGN KEY (tenant_id) REFERENCES tenant_info (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE iam_group_account (
    group_id BIGINT NOT NULL,
    user_id BIGINT NOT NULL,
    PRIMARY KEY (group_id, user_id),
    CONSTRAINT fk_group_account_group FOREIGN KEY (group_id) REFERENCES iam_user_group (id) ON DELETE CASCADE,
    CONSTRAINT fk_group_account_user FOREIGN KEY (user_id) REFERENCES iam_user (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE iam_group_member (
    group_id BIGINT NOT NULL,
    member_id BIGINT NOT NULL,
    PRIMARY KEY (group_id, member_id),
    CONSTRAINT fk_group_member_group FOREIGN KEY (group_id) REFERENCES iam_user_group (id) ON DELETE CASCADE,
    CONSTRAINT fk_group_member_member FOREIGN KEY (member_id) REFERENCES tenant_member (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
