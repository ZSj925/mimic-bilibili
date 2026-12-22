package zsj.bilibilinteraction.service.impl;

import cn.dev33.satoken.stp.StpUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DuplicateKeyException;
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
import zsj.bilibilivideo.pojo.vo.VideoCardVO;
import zsj.bilibilinteraction.mapper.VideoCoinMapper;
import zsj.bilibilinteraction.mapper.VideoFavoriteMapper;
import zsj.bilibilinteraction.mapper.VideoLikeMapper;
import zsj.bilibilinteraction.pojo.dto.CoinDTO;
import zsj.bilibilinteraction.pojo.dto.FavoriteListDTO;
import zsj.bilibilinteraction.pojo.entity.VideoCoinEntity;
import zsj.bilibilinteraction.pojo.entity.VideoFavoriteEntity;
import zsj.bilibilinteraction.pojo.entity.VideoLikeEntity;
import zsj.bilibilinteraction.pojo.vo.CoinVO;
import zsj.bilibilinteraction.pojo.vo.FavoriteVO;
import zsj.bilibilinteraction.pojo.vo.FavoriteVideoRow;
import zsj.bilibilinteraction.pojo.vo.InteractionVO;
import zsj.bilibilinteraction.pojo.vo.LikeVO;
import zsj.bilibilinteraction.service.InteractionService;

import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 互动服务实现：点赞、投币、收藏。
 *
 * <p>计数使用原子 SQL 更新，不做「先查后写」；幂等由唯一索引兜底。</p>
 */
@Slf4j
@Service
public class InteractionServiceImpl implements InteractionService {

    /**
     * 每人每个视频最多投币数
     */
    private static final int MAX_COIN_PER_VIDEO = 2;

    private final VideoLikeMapper videoLikeMapper;
    private final VideoCoinMapper videoCoinMapper;
    private final VideoFavoriteMapper videoFavoriteMapper;
    private final VideoMapper videoMapper;
    private final UserMapper userMapper;

    public InteractionServiceImpl(VideoLikeMapper videoLikeMapper,
                                  VideoCoinMapper videoCoinMapper,
                                  VideoFavoriteMapper videoFavoriteMapper,
                                  VideoMapper videoMapper,
                                  UserMapper userMapper) {
        this.videoLikeMapper = videoLikeMapper;
        this.videoCoinMapper = videoCoinMapper;
        this.videoFavoriteMapper = videoFavoriteMapper;
        this.videoMapper = videoMapper;
        this.userMapper = userMapper;
    }

    // ==================== 点赞 ====================

    @Override
    public Result<LikeVO> like(Long videoId) {
        checkVideo(videoId);
        Long userId = StpUtil.getLoginIdAsLong();

        // 先查是否已点赞，已点赞直接返回，保证幂等且计数不重复增加
        boolean exists = videoLikeMapper.exists(new LambdaQueryWrapper<VideoLikeEntity>()
                .eq(VideoLikeEntity::getUserId, userId)
                .eq(VideoLikeEntity::getVideoId, videoId));

        if (!exists) {
            VideoLikeEntity entity = new VideoLikeEntity();
            entity.setUserId(userId);
            entity.setVideoId(videoId);
            try {
                videoLikeMapper.insert(entity);
                // 唯一索引兜底：并发下两个请求都通过了上面的 exists 判断
                incrementLikeCount(videoId, 1);
            } catch (DuplicateKeyException e) {
                log.debug("重复点赞，按幂等处理，videoId={}, userId={}", videoId, userId);
            }
        }

        VideoEntity video = videoMapper.selectById(videoId);
        LikeVO vo = new LikeVO();
        vo.setLiked(true);
        vo.setLikeCount(video.getLikeCount());
        return Result.ok(vo);
    }

    @Override
    public Result<LikeVO> unlike(Long videoId) {
        checkVideo(videoId);
        Long userId = StpUtil.getLoginIdAsLong();

        int deleted = videoLikeMapper.delete(new LambdaQueryWrapper<VideoLikeEntity>()
                .eq(VideoLikeEntity::getUserId, userId)
                .eq(VideoLikeEntity::getVideoId, videoId));

        // 只有真正删掉了才减计数，保证幂等且不会减为负数
        if (deleted > 0) {
            decrementLikeCount(videoId);
        }

        VideoEntity video = videoMapper.selectById(videoId);
        LikeVO vo = new LikeVO();
        vo.setLiked(false);
        vo.setLikeCount(video.getLikeCount());
        return Result.ok(vo);
    }

    // ==================== 投币 ====================

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Result<CoinVO> coin(Long videoId, CoinDTO dto) {
        checkVideo(videoId);
        Long userId = StpUtil.getLoginIdAsLong();

        int count = dto.getCount() == null ? 1 : dto.getCount();
        if (count < 1 || count > MAX_COIN_PER_VIDEO) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "count 必须是 1 或 2");
        }

        // 1. 查已有投币记录，校验上限
        VideoCoinEntity existing = videoCoinMapper.selectOne(
                new LambdaQueryWrapper<VideoCoinEntity>()
                        .eq(VideoCoinEntity::getUserId, userId)
                        .eq(VideoCoinEntity::getVideoId, videoId));

        int already = existing == null || existing.getCoinCount() == null
                ? 0 : existing.getCoinCount();
        if (already + count > MAX_COIN_PER_VIDEO) {
            throw new BusinessException(ResultCode.COIN_LIMIT_EXCEEDED);
        }

        // 2. 扣余额：条件更新，影响行数为 0 说明余额不足，避免并发超扣
        int deducted = userMapper.update(null,
                new LambdaUpdateWrapper<UserEntity>()
                        .eq(UserEntity::getId, userId)
                        .ge(UserEntity::getCoin, count)
                        .setSql("coin = coin - " + count));
        if (deducted == 0) {
            throw new BusinessException(ResultCode.COIN_NOT_ENOUGH);
        }

        // 3. 插或更新投币记录
        if (existing == null) {
            VideoCoinEntity entity = new VideoCoinEntity();
            entity.setUserId(userId);
            entity.setVideoId(videoId);
            entity.setCoinCount(count);
            videoCoinMapper.insert(entity);
        } else {
            videoCoinMapper.update(null,
                    new LambdaUpdateWrapper<VideoCoinEntity>()
                            .eq(VideoCoinEntity::getId, existing.getId())
                            .setSql("coin_count = coin_count + " + count));
        }

        // 4. 视频投币数原子累加
        videoMapper.update(null,
                new LambdaUpdateWrapper<VideoEntity>()
                        .eq(VideoEntity::getId, videoId)
                        .setSql("coin_count = coin_count + " + count));

        // 5. 组装返回
        VideoEntity video = videoMapper.selectById(videoId);
        UserEntity user = userMapper.selectById(userId);

        CoinVO vo = new CoinVO();
        vo.setCoined(true);
        vo.setCoinCount(video.getCoinCount());
        vo.setMyCoinCount(already + count);
        vo.setRemainCoin(user.getCoin());
        return Result.ok(vo);
    }

    // ==================== 收藏 ====================

    @Override
    public Result<FavoriteVO> favorite(Long videoId) {
        checkVideo(videoId);
        Long userId = StpUtil.getLoginIdAsLong();

        boolean exists = videoFavoriteMapper.exists(new LambdaQueryWrapper<VideoFavoriteEntity>()
                .eq(VideoFavoriteEntity::getUserId, userId)
                .eq(VideoFavoriteEntity::getVideoId, videoId));

        if (!exists) {
            VideoFavoriteEntity entity = new VideoFavoriteEntity();
            entity.setUserId(userId);
            entity.setVideoId(videoId);
            try {
                videoFavoriteMapper.insert(entity);
                incrementFavoriteCount(videoId, 1);
            } catch (DuplicateKeyException e) {
                log.debug("重复收藏，按幂等处理，videoId={}, userId={}", videoId, userId);
            }
        }

        VideoEntity video = videoMapper.selectById(videoId);
        FavoriteVO vo = new FavoriteVO();
        vo.setFavorited(true);
        vo.setFavoriteCount(video.getFavoriteCount());
        return Result.ok(vo);
    }

    @Override
    public Result<FavoriteVO> unfavorite(Long videoId) {
        checkVideo(videoId);
        Long userId = StpUtil.getLoginIdAsLong();

        int deleted = videoFavoriteMapper.delete(new LambdaQueryWrapper<VideoFavoriteEntity>()
                .eq(VideoFavoriteEntity::getUserId, userId)
                .eq(VideoFavoriteEntity::getVideoId, videoId));

        if (deleted > 0) {
            decrementFavoriteCount(videoId);
        }

        VideoEntity video = videoMapper.selectById(videoId);
        FavoriteVO vo = new FavoriteVO();
        vo.setFavorited(false);
        vo.setFavoriteCount(video.getFavoriteCount());
        return Result.ok(vo);
    }

    @Override
    @Transactional(readOnly = true)
    public Result<PageVO<VideoCardVO>> listFavorites(FavoriteListDTO query) {
        Long userId = StpUtil.getLoginIdAsLong();
        Page<FavoriteVideoRow> pageParam = new Page<>(query.getPage(), query.getSize());
        IPage<FavoriteVideoRow> result = videoFavoriteMapper.selectFavoritePage(pageParam, userId);

        List<FavoriteVideoRow> rows = result.getRecords();
        if (rows.isEmpty()) {
            return Result.ok(PageVO.of(Collections.emptyList(),
                    result.getTotal(), result.getCurrent(), result.getSize()));
        }

        // 批量查作者，避免逐条查询；已逻辑删除的作者不会返回，author 按 null 处理
        Set<Long> authorIds = rows.stream()
                .map(FavoriteVideoRow::getAuthorId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        Map<Long, UserEntity> authorMap = authorIds.isEmpty()
                ? Collections.emptyMap()
                : userMapper.selectBatchIds(authorIds).stream()
                        .collect(Collectors.toMap(UserEntity::getId, Function.identity()));

        List<VideoCardVO> records = rows.stream()
                .map(row -> toFavoriteCard(row, authorMap.get(row.getAuthorId())))
                .toList();
        return Result.ok(PageVO.of(records, result.getTotal(),
                result.getCurrent(), result.getSize()));
    }

    // ==================== 状态查询 ====================

    @Override
    public Result<InteractionVO> interaction(Long videoId) {
        VideoEntity video = checkVideo(videoId);
        Long userId = StpUtil.getLoginIdAsLong();

        boolean liked = videoLikeMapper.exists(new LambdaQueryWrapper<VideoLikeEntity>()
                .eq(VideoLikeEntity::getUserId, userId)
                .eq(VideoLikeEntity::getVideoId, videoId));

        boolean favorited = videoFavoriteMapper.exists(new LambdaQueryWrapper<VideoFavoriteEntity>()
                .eq(VideoFavoriteEntity::getUserId, userId)
                .eq(VideoFavoriteEntity::getVideoId, videoId));

        VideoCoinEntity coin = videoCoinMapper.selectOne(
                new LambdaQueryWrapper<VideoCoinEntity>()
                        .eq(VideoCoinEntity::getUserId, userId)
                        .eq(VideoCoinEntity::getVideoId, videoId));

        int myCoinCount = coin == null || coin.getCoinCount() == null ? 0 : coin.getCoinCount();

        InteractionVO vo = new InteractionVO();
        vo.setVideoId(videoId);
        vo.setLiked(liked);
        vo.setCoined(myCoinCount > 0);
        vo.setFavorited(favorited);
        vo.setMyCoinCount(myCoinCount);
        vo.setLikeCount(video.getLikeCount());
        vo.setCoinCount(video.getCoinCount());
        vo.setFavoriteCount(video.getFavoriteCount());
        return Result.ok(vo);
    }

    // ==================== 内部方法 ====================

    /**
     * 校验视频存在且已发布，返回视频实体。
     *
     * <p>统一使用视频域的 {@link ResultCode#VIDEO_NOT_FOUND}（20002），
     * 不再单独定义互动域「视频不存在」错误码，避免前端处理两套。</p>
     */
    private VideoEntity checkVideo(Long videoId) {
        VideoEntity video = videoMapper.selectById(videoId);
        if (video == null || video.getStatus() == null || video.getStatus() != 1) {
            throw new BusinessException(ResultCode.VIDEO_NOT_FOUND);
        }
        return video;
    }

    private void incrementLikeCount(Long videoId, int delta) {
        videoMapper.update(null,
                new LambdaUpdateWrapper<VideoEntity>()
                        .eq(VideoEntity::getId, videoId)
                        .setSql("like_count = like_count + " + delta));
    }

    /**
     * 点赞数减一，用 GREATEST 防止减为负数。
     */
    private void decrementLikeCount(Long videoId) {
        videoMapper.update(null,
                new LambdaUpdateWrapper<VideoEntity>()
                        .eq(VideoEntity::getId, videoId)
                        .setSql("like_count = GREATEST(like_count - 1, 0)"));
    }

    private void incrementFavoriteCount(Long videoId, int delta) {
        videoMapper.update(null,
                new LambdaUpdateWrapper<VideoEntity>()
                        .eq(VideoEntity::getId, videoId)
                        .setSql("favorite_count = favorite_count + " + delta));
    }

    private void decrementFavoriteCount(Long videoId) {
        videoMapper.update(null,
                new LambdaUpdateWrapper<VideoEntity>()
                        .eq(VideoEntity::getId, videoId)
                        .setSql("favorite_count = GREATEST(favorite_count - 1, 0)"));
    }

    /**
     * 收藏列表查询行转视频卡片。
     */
    private VideoCardVO toFavoriteCard(FavoriteVideoRow row, UserEntity author) {
        VideoCardVO vo = new VideoCardVO();
        vo.setId(row.getVideoId());
        vo.setTitle(row.getTitle());
        vo.setCoverUrl(row.getCoverUrl());
        vo.setDuration(row.getDuration());
        vo.setPlayCount(row.getPlayCount());
        vo.setDanmakuCount(row.getDanmakuCount());
        vo.setCreateTime(row.getCreateTime());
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
