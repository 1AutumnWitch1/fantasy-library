package com.fantasylibrary.persistence.mapper;

import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Update;

@Mapper
public interface DownloadStatisticsMapper {
    @Insert("""
            INSERT /*+ IGNORE_ROW_ON_DUPKEY_INDEX(fl_game_download_total (work_id)) */
            INTO fl_game_download_total (work_id)
            SELECT work_id FROM fl_game_download WHERE id = #{nodeId} AND file_name IS NOT NULL
            """)
    void prepareDownloadTotal(long nodeId);

    @Update("""
            UPDATE fl_game_download_total SET download_count = download_count + 1
            WHERE work_id = (SELECT work_id FROM fl_game_download WHERE id = #{nodeId} AND file_name IS NOT NULL)
            """)
    void countDownload(long nodeId);
}
