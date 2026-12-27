CREATE TABLE iam_role_account (
    role_id BIGINT NOT NULL,
    user_id BIGINT NOT NULL,
    PRIMARY KEY (role_id, user_id),
    CONSTRAINT fk_role_account_role FOREIGN KEY (role_id) REFERENCES iam_role (id) ON DELETE CASCADE,
    CONSTRAINT fk_role_account_user_id FOREIGN KEY (user_id) REFERENCES iam_user (id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE iam_role_member (
    role_id BIGINT NOT NULL,
    member_id BIGINT NOT NULL,
    PRIMARY KEY (role_id, member_id),
    CONSTRAINT fk_role_member_role FOREIGN KEY (role_id) REFERENCES iam_role (id) ON DELETE CASCADE,
    CONSTRAINT fk_role_member_member_id FOREIGN KEY (member_id) REFERENCES tenant_member (id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE iam_role_group (
    role_id BIGINT NOT NULL,
    group_id BIGINT NOT NULL,
    PRIMARY KEY (role_id, group_id),
    CONSTRAINT fk_role_group_role FOREIGN KEY (role_id) REFERENCES iam_role (id) ON DELETE CASCADE,
    CONSTRAINT fk_role_group_group_id FOREIGN KEY (group_id) REFERENCES iam_user_group (id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
