package zsj.bilibilinteraction.service.impl;

import cn.dev33.satoken.stp.StpUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import zsj.bilibilicommon.exception.BusinessException;
import zsj.bilibilicommon.result.PageVO;
import zsj.bilibilicommon.result.Result;
import zsj.bilibilicommon.result.ResultCode;
import zsj.bilibiliuser.mapper.UserMapper;
import zsj.bilibiliuser.pojo.entity.UserEntity;
import zsj.bilibilivideo.mapper.VideoMapper;
import zsj.bilibilivideo.pojo.entity.VideoEntity;
import zsj.bilibilivideo.pojo.vo.UserBriefVO;
import zsj.bilibilinteraction.mapper.WatchHistoryMapper;
import zsj.bilibilinteraction.pojo.dto.HistoryListDTO;
import zsj.bilibilinteraction.pojo.dto.ProgressReportDTO;
import zsj.bilibilinteraction.pojo.entity.WatchHistoryEntity;
import zsj.bilibilinteraction.pojo.vo.HistoryProgressVO;
import zsj.bilibilinteraction.pojo.vo.HistoryVideoRow;
import zsj.bilibilinteraction.pojo.vo.HistoryVideoVO;
import zsj.bilibilinteraction.service.WatchHistoryService;

import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 观看历史服务实现。
 *
 * <p>进度上报只维护 watch_history，不修改 video 的播放量等计数；
 * 历史列表只返回已发布且未逻辑删除的视频。</p>
 */
@Service
public class WatchHistoryServiceImpl implements WatchHistoryService {

    private final WatchHistoryMapper watchHistoryMapper;
    private final VideoMapper videoMapper;
    private final UserMapper userMapper;

    public WatchHistoryServiceImpl(WatchHistoryMapper watchHistoryMapper,
                                   VideoMapper videoMapper,
                                   UserMapper userMapper) {
        this.watchHistoryMapper = watchHistoryMapper;
        this.videoMapper = videoMapper;
        this.userMapper = userMapper;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Result<HistoryProgressVO> reportProgress(Long videoId, ProgressReportDTO dto) {
        // 只允许对已发布且未删除的视频记录进度；与收藏接口保持一致返回 VIDEO_NOT_FOUND
        VideoEntity video = videoMapper.selectById(videoId);
        if (video == null || video.getStatus() == null || video.getStatus() != 1) {
            throw new BusinessException(ResultCode.VIDEO_NOT_FOUND);
        }

        Long userId = StpUtil.getLoginIdAsLong();
        int duration = video.getDuration() == null ? 0 : Math.max(video.getDuration(), 0);
        int requested = Math.max(dto.getProgressSeconds(), 0);
        int progress = Math.min(requested, duration);
        // 与 DATETIME(3) 精度对齐，避免返回给前端的秒数与落库值在进位边界上不一致
        LocalDateTime now = LocalDateTime.now().truncatedTo(ChronoUnit.MILLIS);

        watchHistoryMapper.upsertProgress(IdWorker.getId(), userId, videoId, progress, now);

        HistoryProgressVO vo = new HistoryProgressVO();
        vo.setVideoId(videoId);
        vo.setProgressSeconds(progress);
        vo.setLastWatchTime(now);
        return Result.ok(vo);
    }

    @Override
    @Transactional(readOnly = true)
    public Result<PageVO<HistoryVideoVO>> listHistory(HistoryListDTO query) {
        Long userId = StpUtil.getLoginIdAsLong();
        Page<HistoryVideoRow> pageParam = new Page<>(query.getPage(), query.getSize());
        IPage<HistoryVideoRow> result = watchHistoryMapper.selectHistoryPage(pageParam, userId);

        List<HistoryVideoRow> rows = result.getRecords();
        if (rows.isEmpty()) {
            return Result.ok(PageVO.of(Collections.emptyList(),
                    result.getTotal(), result.getCurrent(), result.getSize()));
        }

        // 批量查作者，避免逐条查询；已逻辑删除的作者不会返回，author 按 null 处理
        Set<Long> authorIds = rows.stream()
                .map(HistoryVideoRow::getAuthorId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        Map<Long, UserEntity> authorMap = authorIds.isEmpty()
                ? Collections.emptyMap()
                : userMapper.selectBatchIds(authorIds).stream()
                        .collect(Collectors.toMap(UserEntity::getId, Function.identity()));

        List<HistoryVideoVO> records = rows.stream()
                .map(row -> toHistoryVO(row, authorMap.get(row.getAuthorId())))
                .toList();
        return Result.ok(PageVO.of(records, result.getTotal(),
                result.getCurrent(), result.getSize()));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Result<Void> deleteHistory(Long videoId) {
        Long userId = StpUtil.getLoginIdAsLong();
        // 不校验视频是否仍可见：被删除/下架视频的孤立历史也要允许用户清理
        watchHistoryMapper.delete(new LambdaQueryWrapper<WatchHistoryEntity>()
                .eq(WatchHistoryEntity::getUserId, userId)
                .eq(WatchHistoryEntity::getVideoId, videoId));
        return Result.ok();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Result<Void> clearHistory() {
        Long userId = StpUtil.getLoginIdAsLong();
        watchHistoryMapper.delete(new LambdaQueryWrapper<WatchHistoryEntity>()
                .eq(WatchHistoryEntity::getUserId, userId));
        return Result.ok();
    }

    /**
     * 历史查询行 + 作者实体转历史列表项。
     */
    private HistoryVideoVO toHistoryVO(HistoryVideoRow row, UserEntity author) {
        HistoryVideoVO vo = new HistoryVideoVO();
        vo.setId(row.getVideoId());
        vo.setTitle(row.getTitle());
        vo.setCoverUrl(row.getCoverUrl());
        vo.setDuration(row.getDuration());
        vo.setPlayCount(row.getPlayCount());
        vo.setDanmakuCount(row.getDanmakuCount());
        vo.setCreateTime(row.getCreateTime());
        vo.setProgressSeconds(row.getProgressSeconds());
        vo.setLastWatchTime(row.getLastWatchTime());
        vo.setAuthor(toUserBrief(author));
        return vo;
    }

    /**
     * 用户实体转作者简要信息；作者不存在时返回 null。
     */
    private UserBriefVO toUserBrief(UserEntity user) {
        if (user == null) {
            return null;
        }
        UserBriefVO vo = new UserBriefVO();
        vo.setId(user.getId());
        vo.setNickname(user.getNickname());
        vo.setAvatar(user.getAvatar());
        return vo;
    }
}
