CREATE TABLE tenant_platform_role_grant (
    member_id BIGINT NOT NULL,
    role_code VARCHAR(64) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    PRIMARY KEY (member_id, role_code),
    CONSTRAINT fk_tenant_platform_role_member FOREIGN KEY (member_id) REFERENCES tenant_member (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE biz_package (
    id BIGINT NOT NULL AUTO_INCREMENT,
    biz_id BIGINT NOT NULL,
    name VARCHAR(128) NOT NULL,
    version BIGINT NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    UNIQUE KEY uk_package_biz_id (biz_id, id),
    CONSTRAINT fk_package_biz FOREIGN KEY (biz_id) REFERENCES biz_domain (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE biz_package_permission (
    package_id BIGINT NOT NULL,
    permission_key VARCHAR(255) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    PRIMARY KEY (package_id, permission_key),
    CONSTRAINT fk_package_permission_package FOREIGN KEY (package_id) REFERENCES biz_package (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE tenant_package_grant (
    biz_id BIGINT NOT NULL,
    tenant_id BIGINT NOT NULL,
    package_id BIGINT NOT NULL,
    namespace_id BIGINT NOT NULL,
    PRIMARY KEY (tenant_id, package_id),
    CONSTRAINT fk_package_grant_namespace FOREIGN KEY (biz_id, namespace_id)
        REFERENCES iam_namespace (biz_id, id),
    CONSTRAINT fk_package_grant_scoped_tenant FOREIGN KEY (namespace_id, tenant_id)
        REFERENCES tenant_info (namespace_id, id),
    CONSTRAINT fk_package_grant_package FOREIGN KEY (biz_id, package_id)
        REFERENCES biz_package (biz_id, id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE tenant_role (
    id BIGINT NOT NULL AUTO_INCREMENT,
    tenant_id BIGINT NOT NULL,
    name VARCHAR(128) NOT NULL,
    version BIGINT NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    UNIQUE KEY uk_role_tenant_id (tenant_id, id),
    UNIQUE KEY uk_role_tenant_name (tenant_id, name),
    CONSTRAINT fk_role_tenant FOREIGN KEY (tenant_id) REFERENCES tenant_info (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE tenant_role_permission (
    role_id BIGINT NOT NULL,
    permission_key VARCHAR(255) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    PRIMARY KEY (role_id, permission_key),
    CONSTRAINT fk_role_permission_role FOREIGN KEY (role_id) REFERENCES tenant_role (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

ALTER TABLE tenant_member ADD CONSTRAINT uk_member_tenant_id UNIQUE (tenant_id, id);

CREATE TABLE tenant_role_grant (
    tenant_id BIGINT NOT NULL,
    member_id BIGINT NOT NULL,
    role_id BIGINT NOT NULL,
    PRIMARY KEY (member_id, role_id),
    CONSTRAINT fk_role_grant_member FOREIGN KEY (tenant_id, member_id)
        REFERENCES tenant_member (tenant_id, id),
    CONSTRAINT fk_role_grant_role FOREIGN KEY (tenant_id, role_id)
        REFERENCES tenant_role (tenant_id, id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
