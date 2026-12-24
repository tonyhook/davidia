ALTER TABLE iam_user ADD COLUMN owner_tenant_id BIGINT;
ALTER TABLE iam_user ADD CONSTRAINT fk_user_owner
    FOREIGN KEY (namespace_id, owner_tenant_id) REFERENCES tenant_info(namespace_id, id);
