-- Extend the existing inbox and persist the selected accounts on community content.
DECLARE
    found NUMBER;

    PROCEDURE allow_null(column_key VARCHAR2) IS
        required_column NUMBER;
    BEGIN
        SELECT COUNT(*) INTO required_column FROM user_tab_columns
        WHERE table_name = 'FL_INBOX_NOTICE' AND column_name = column_key AND nullable = 'N';
        IF required_column != 0 THEN
            EXECUTE IMMEDIATE 'ALTER TABLE fl_inbox_notice MODIFY (' || column_key || ' NULL)';
        END IF;
    END;

    PROCEDURE add_notice_column(column_key VARCHAR2, definition VARCHAR2) IS
        present NUMBER;
    BEGIN
        SELECT COUNT(*) INTO present FROM user_tab_columns
        WHERE table_name = 'FL_INBOX_NOTICE' AND column_name = column_key;
        IF present = 0 THEN
            EXECUTE IMMEDIATE 'ALTER TABLE fl_inbox_notice ADD (' || column_key || ' ' || definition || ')';
        END IF;
    END;

    PROCEDURE create_table(table_key VARCHAR2, ddl VARCHAR2) IS
        present NUMBER;
    BEGIN
        SELECT COUNT(*) INTO present FROM user_tables WHERE table_name = table_key;
        IF present = 0 THEN EXECUTE IMMEDIATE ddl; END IF;
    END;

    PROCEDURE create_index(index_key VARCHAR2, ddl VARCHAR2) IS
        present NUMBER;
    BEGIN
        SELECT COUNT(*) INTO present FROM user_indexes WHERE index_name = index_key;
        IF present = 0 THEN EXECUTE IMMEDIATE ddl; END IF;
    END;
BEGIN
    allow_null('ACTOR_ID');
    allow_null('POST_ID');
    add_notice_column('SYSTEM_TITLE', 'VARCHAR2(120 CHAR)');
    add_notice_column('SYSTEM_EXCERPT', 'VARCHAR2(180 CHAR)');

    SELECT COUNT(*) INTO found FROM user_constraints
    WHERE table_name = 'FL_INBOX_NOTICE' AND constraint_name = 'FL_INBOX_KIND_CK'
      AND INSTR(search_condition_vc, 'COMMENT_LIKE') = 0;
    IF found != 0 THEN
        EXECUTE IMMEDIATE 'ALTER TABLE fl_inbox_notice DROP CONSTRAINT fl_inbox_kind_ck';
    END IF;
    SELECT COUNT(*) INTO found FROM user_constraints
    WHERE table_name = 'FL_INBOX_NOTICE' AND constraint_name = 'FL_INBOX_KIND_CK';
    IF found = 0 THEN
        EXECUTE IMMEDIATE q'[
            ALTER TABLE fl_inbox_notice ADD CONSTRAINT fl_inbox_kind_ck CHECK (
                (kind = 'SYSTEM' AND actor_id IS NULL AND post_id IS NULL AND comment_id IS NULL AND system_title IS NOT NULL)
                OR (actor_id IS NOT NULL AND post_id IS NOT NULL AND system_title IS NULL AND system_excerpt IS NULL AND (
                    (kind = 'POST_LIKE' AND comment_id IS NULL)
                    OR kind = 'MENTION'
                    OR (kind IN ('POST_COMMENT', 'COMMENT_REPLY', 'COMMENT_LIKE') AND comment_id IS NOT NULL)
                ))
            )]';
    END IF;

    SELECT COUNT(*) INTO found FROM user_constraints
    WHERE table_name = 'FL_INBOX_NOTICE' AND constraint_name = 'FL_INBOX_EVENT_UQ';
    IF found != 0 THEN
        EXECUTE IMMEDIATE 'ALTER TABLE fl_inbox_notice DROP CONSTRAINT fl_inbox_event_uq DROP INDEX';
    END IF;
    create_index('FL_INBOX_EVENT_UQ', q'[
        CREATE UNIQUE INDEX fl_inbox_event_uq ON fl_inbox_notice (
            CASE WHEN kind != 'SYSTEM' THEN recipient_id END,
            CASE WHEN kind != 'SYSTEM' THEN actor_id END,
            CASE WHEN kind != 'SYSTEM' THEN post_id END,
            CASE WHEN kind != 'SYSTEM' THEN kind END,
            CASE WHEN kind != 'SYSTEM' THEN NVL(comment_id, 0) END
        )]');

    create_table('FL_POST_MENTION', q'[
        CREATE TABLE fl_post_mention (
            post_id NUMBER(18) NOT NULL REFERENCES fl_forum_post (id) ON DELETE CASCADE,
            user_id NUMBER(18) NOT NULL REFERENCES fl_account (id) ON DELETE CASCADE,
            display_name VARCHAR2(60 CHAR) NOT NULL,
            CONSTRAINT fl_post_mention_pk PRIMARY KEY (post_id, user_id)
        )]');
    create_table('FL_COMMENT_MENTION', q'[
        CREATE TABLE fl_comment_mention (
            comment_id NUMBER(18) NOT NULL REFERENCES fl_forum_comment (id) ON DELETE CASCADE,
            user_id NUMBER(18) NOT NULL REFERENCES fl_account (id) ON DELETE CASCADE,
            display_name VARCHAR2(60 CHAR) NOT NULL,
            CONSTRAINT fl_comment_mention_pk PRIMARY KEY (comment_id, user_id)
        )]');
    create_index('FL_POST_MENTION_USER_IX', 'CREATE INDEX fl_post_mention_user_ix ON fl_post_mention (user_id)');
    create_index('FL_COMMENT_MENTION_USER_IX', 'CREATE INDEX fl_comment_mention_user_ix ON fl_comment_mention (user_id)');
    create_index('FL_INBOX_UNREAD_IX', 'CREATE INDEX fl_inbox_unread_ix ON fl_inbox_notice (recipient_id, read_at)');
    create_index('FL_ACCOUNT_MENTION_NAME_IX',
                 'CREATE INDEX fl_account_mention_name_ix ON fl_account (LOWER(display_name), is_deleted)');
END;
/
