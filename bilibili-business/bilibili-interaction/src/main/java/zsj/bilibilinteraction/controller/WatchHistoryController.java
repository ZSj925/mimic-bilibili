package zsj.bilibilinteraction.controller;

import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import zsj.bilibilicommon.result.PageVO;
import zsj.bilibilicommon.result.Result;
import zsj.bilibilinteraction.pojo.dto.HistoryListDTO;
import zsj.bilibilinteraction.pojo.dto.ProgressReportDTO;
import zsj.bilibilinteraction.pojo.vo.HistoryProgressVO;
import zsj.bilibilinteraction.pojo.vo.HistoryVideoVO;
import zsj.bilibilinteraction.service.WatchHistoryService;

/**
 * 观看历史相关接口：进度上报、历史列表、删除与清空。
 */
@RestController
public class WatchHistoryController {

    private final WatchHistoryService watchHistoryService;

    public WatchHistoryController(WatchHistoryService watchHistoryService) {
        this.watchHistoryService = watchHistoryService;
    }

    /**
     * 上报当前用户对某视频的观看进度
     *
     * @param id  视频 ID
     * @param dto 观看进度（秒）
     * @return 截断后的观看进度与最近观看时间
     */
    @PutMapping("/videos/{id}/progress")
    public Result<HistoryProgressVO> reportProgress(@PathVariable("id") Long id,
                                                     @Valid @RequestBody ProgressReportDTO dto) {
        return watchHistoryService.reportProgress(id, dto);
    }

    /**
     * 分页查询当前用户的观看历史
     *
     * @param query 分页参数
     * @return 观看历史分页
     */
    @GetMapping("/users/me/history")
    public Result<PageVO<HistoryVideoVO>> listHistory(@Valid HistoryListDTO query) {
        return watchHistoryService.listHistory(query);
    }

    /**
     * 删除当前用户对某视频的观看历史（幂等）
     *
     * @param videoId 视频 ID
     * @return 无数据
     */
    @DeleteMapping("/users/me/history/{videoId}")
    public Result<Void> deleteHistory(@PathVariable("videoId") Long videoId) {
        return watchHistoryService.deleteHistory(videoId);
    }

    /**
     * 清空当前用户的全部观看历史（幂等）
     *
     * @return 无数据
     */
    @DeleteMapping("/users/me/history")
    public Result<Void> clearHistory() {
        return watchHistoryService.clearHistory();
    }
}
