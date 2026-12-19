CREATE TABLE biz_plugin (
    biz_id BIGINT NOT NULL,
    plugin_slug VARCHAR(32) NOT NULL,
    enabled BOOLEAN NOT NULL DEFAULT TRUE,
    display_order INT NOT NULL DEFAULT 0,
    version BIGINT NOT NULL DEFAULT 0,
    PRIMARY KEY (biz_id, plugin_slug),
    KEY idx_biz_plugin_order (biz_id, enabled, display_order, plugin_slug),
    CONSTRAINT fk_biz_plugin_domain FOREIGN KEY (biz_id) REFERENCES biz_domain (id),
    CONSTRAINT chk_biz_plugin_order CHECK (display_order >= 0)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
