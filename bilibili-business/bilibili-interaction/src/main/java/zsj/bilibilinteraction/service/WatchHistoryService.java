package zsj.bilibilinteraction.service;

import zsj.bilibilicommon.result.PageVO;
import zsj.bilibilicommon.result.Result;
import zsj.bilibilinteraction.pojo.dto.HistoryListDTO;
import zsj.bilibilinteraction.pojo.dto.ProgressReportDTO;
import zsj.bilibilinteraction.pojo.vo.HistoryProgressVO;
import zsj.bilibilinteraction.pojo.vo.HistoryVideoVO;

/**
 * 观看历史服务：进度上报、历史列表、删除与清空。
 */
public interface WatchHistoryService {

    /**
     * 上报当前用户对某视频的观看进度（按用户 + 视频 upsert）。
     *
     * @param videoId 视频 ID
     * @param dto     观看进度（秒）
     * @return 截断到视频时长后的进度与最近观看时间
     */
    Result<HistoryProgressVO> reportProgress(Long videoId, ProgressReportDTO dto);

    /**
     * 分页查询当前用户的观看历史，按最近观看时间倒序。
     *
     * @param query 分页参数
     * @return 当前页历史记录
     */
    Result<PageVO<HistoryVideoVO>> listHistory(HistoryListDTO query);

    /**
     * 删除当前用户对某视频的观看历史（幂等）。
     *
     * @param videoId 视频 ID
     * @return 无数据
     */
    Result<Void> deleteHistory(Long videoId);

    /**
     * 清空当前用户的全部观看历史（幂等）。
     *
     * @return 无数据
     */
    Result<Void> clearHistory();
}
