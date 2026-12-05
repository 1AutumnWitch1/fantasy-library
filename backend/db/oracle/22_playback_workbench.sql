-- Forward migration. No playback records are rewritten.
WHENEVER SQLERROR EXIT SQL.SQLCODE ROLLBACK
SET DEFINE OFF

DECLARE
    present NUMBER;
    PROCEDURE replace_check(table_name_in VARCHAR2, check_name VARCHAR2,
                            legacy_pattern VARCHAR2, condition_sql VARCHAR2) IS
        named_count NUMBER;
    BEGIN
        SELECT COUNT(*) INTO named_count FROM user_constraints WHERE constraint_name = check_name;
        IF named_count = 0 THEN
            FOR old_check IN (
                SELECT constraint_name FROM user_constraints
                WHERE table_name = table_name_in AND constraint_type = 'C'
                  AND REPLACE(REPLACE(UPPER(search_condition_vc), ' ', ''), '"', '') LIKE legacy_pattern
            ) LOOP
                EXECUTE IMMEDIATE 'ALTER TABLE ' || table_name_in || ' DROP CONSTRAINT ' ||
                    DBMS_ASSERT.ENQUOTE_NAME(old_check.constraint_name);
            END LOOP;
            EXECUTE IMMEDIATE 'ALTER TABLE ' || table_name_in || ' ADD CONSTRAINT ' || check_name ||
                ' CHECK (' || condition_sql || ')';
        END IF;
    END;
BEGIN
    SELECT COUNT(*) INTO present FROM user_tab_columns
    WHERE table_name = 'FL_EPISODE_SOURCE' AND column_name = 'DURATION_SECONDS';
    IF present = 0 THEN
        EXECUTE IMMEDIATE 'ALTER TABLE fl_episode_source ADD (duration_seconds NUMBER(7))';
    END IF;
    replace_check('FL_EPISODE_SOURCE', 'FL_EP_SOURCE_DURATION_CK', 'DURATION_SECONDS>0', 'duration_seconds > 0');
    replace_check('FL_EPISODE_SOURCE', 'FL_EP_SOURCE_FORMAT_CK', 'FORMATIN(%MP4%WEBM%)',
        q'[format IN ('MP4','WEBM','HLS')]');
    replace_check('FL_EPISODE', 'FL_EP_EDITION_CK', 'EDITIONIN(%EPISODE%PREVIEW%)',
        q'[edition IN ('EPISODE','PREVIEW','OVA','SPECIAL')]');
    replace_check('FL_EPISODE', 'FL_EP_DURATION_CK', 'DURATION_SECONDS>0', 'duration_seconds >= 0');
END;
/

COMMIT;
