CREATE TABLE tenant_invitation (
    token_digest BINARY(32) NOT NULL,
    tenant_id BIGINT NOT NULL,
    issuer_member_id BIGINT NOT NULL,
    expires_at BIGINT NOT NULL,
    PRIMARY KEY (token_digest),
    CONSTRAINT fk_invitation_issuer FOREIGN KEY (tenant_id, issuer_member_id)
        REFERENCES tenant_member (tenant_id, id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
