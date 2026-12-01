-- Completed downloads served by the library. Third-party download links are not included.
WHENEVER SQLERROR EXIT SQL.SQLCODE ROLLBACK
SET DEFINE OFF

BEGIN
    EXECUTE IMMEDIATE q'[
        CREATE TABLE fl_game_download_total (
            work_id NUMBER(18) PRIMARY KEY REFERENCES fl_game(work_id) ON DELETE CASCADE,
            download_count NUMBER(18) DEFAULT 0 NOT NULL CHECK (download_count >= 0)
        )]';
EXCEPTION
    WHEN OTHERS THEN IF SQLCODE <> -955 THEN RAISE; END IF;
END;
/
