CREATE TABLE tenant_invitation (
    id BIGINT NOT NULL AUTO_INCREMENT,
    tenant_id BIGINT NOT NULL,
    issuer_id BIGINT NOT NULL,
    token_digest CHAR(64) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    expires_at BIGINT NOT NULL,
    administrator BOOLEAN NOT NULL,
    approval BOOLEAN NOT NULL,
    recipient_id BIGINT,
    state VARCHAR(16) NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_invitation_digest (token_digest),
    KEY idx_invitation_list (tenant_id, issuer_id, state),
    CONSTRAINT fk_invitation_tenant FOREIGN KEY (tenant_id) REFERENCES tenant_info (id),
    CONSTRAINT fk_invitation_issuer FOREIGN KEY (issuer_id) REFERENCES tenant_member (id),
    CONSTRAINT fk_invitation_recipient FOREIGN KEY (recipient_id) REFERENCES iam_user (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE tenant_invitation_role (
    invitation_id BIGINT NOT NULL,
    role_id BIGINT NOT NULL,
    PRIMARY KEY (invitation_id, role_id),
    CONSTRAINT fk_invitation_role_invitation FOREIGN KEY (invitation_id)
        REFERENCES tenant_invitation (id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
