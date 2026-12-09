package zsj.bilibildanmaku.service.impl;

import cn.dev33.satoken.stp.StpUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import zsj.bilibilicommon.exception.BusinessException;
import zsj.bilibilicommon.result.Result;
import zsj.bilibilicommon.result.ResultCode;
import zsj.bilibildanmaku.mapper.DanmakuMapper;
import zsj.bilibildanmaku.pojo.dto.DanmakuCreateDTO;
import zsj.bilibildanmaku.pojo.dto.DanmakuQueryDTO;
import zsj.bilibildanmaku.pojo.entity.DanmakuEntity;
import zsj.bilibildanmaku.pojo.vo.DanmakuCreateVO;
import zsj.bilibildanmaku.pojo.vo.DanmakuVO;
import zsj.bilibildanmaku.service.DanmakuService;
import zsj.bilibilivideo.mapper.VideoMapper;
import zsj.bilibilivideo.pojo.entity.VideoEntity;

import java.math.BigDecimal;
import java.util.Collections;
import java.util.List;

/**
 * 弹幕服务实现：拉取、发送、删除。
 *
 * <p>发送和删除会同步更新 {@code video.danmaku_count}，用原子 SQL 更新，不做「先查后写」。</p>
 */
@Slf4j
@Service
public class DanmakuServiceImpl implements DanmakuService {

    /**
     * 弹幕默认状态：正常
     */
    private static final int STATUS_NORMAL = 1;

    private final DanmakuMapper danmakuMapper;
    private final VideoMapper videoMapper;

    public DanmakuServiceImpl(DanmakuMapper danmakuMapper, VideoMapper videoMapper) {
        this.danmakuMapper = danmakuMapper;
        this.videoMapper = videoMapper;
    }

    @Override
    public Result<List<DanmakuVO>> list(Long videoId, DanmakuQueryDTO query) {
        // 1. 视频必须存在且已发布
        checkVideo(videoId);

        // 2. 校验时间片
        BigDecimal start = query == null ? null : query.getStart();
        BigDecimal end = query == null ? null : query.getEnd();
        if (start != null && end != null && start.compareTo(end) > 0) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "start 不能大于 end");
        }

        // 3. 查询：只查正常状态，按 time asc, id asc
        LambdaQueryWrapper<DanmakuEntity> wrapper = new LambdaQueryWrapper<DanmakuEntity>()
                .eq(DanmakuEntity::getVideoId, videoId)
                .eq(DanmakuEntity::getStatus, STATUS_NORMAL)
                .ge(start != null, DanmakuEntity::getTime, start)
                .le(end != null, DanmakuEntity::getTime, end)
                .orderByAsc(DanmakuEntity::getTime)
                .orderByAsc(DanmakuEntity::getId);

        List<DanmakuEntity> entities = danmakuMapper.selectList(wrapper);
        if (entities.isEmpty()) {
            return Result.ok(Collections.emptyList());
        }

        // 4. 转 VO
        List<DanmakuVO> records = entities.stream().map(this::toVO).toList();
        return Result.ok(records);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Result<DanmakuCreateVO> create(Long videoId, DanmakuCreateDTO dto) {
        // 1. 视频必须存在且已发布
        VideoEntity video = checkVideo(videoId);

        // 2. 时间点不能超过视频时长
        if (dto.getTime() != null && video.getDuration() != null
                && dto.getTime().compareTo(BigDecimal.valueOf(video.getDuration())) > 0) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "时间点不能超过视频时长");
        }

        // 3. 组装实体，userId 从 token 取，直接发布
        DanmakuEntity entity = new DanmakuEntity();
        entity.setVideoId(videoId);
        entity.setUserId(StpUtil.getLoginIdAsLong());
        entity.setContent(dto.getContent().trim());
        entity.setTime(dto.getTime());
        entity.setColor(dto.getColor() == null ? 16777215 : dto.getColor());
        entity.setType(dto.getType() == null ? 1 : dto.getType());
        entity.setStatus(STATUS_NORMAL);

        danmakuMapper.insert(entity);

        // 4. 视频弹幕数原子 +1
        videoMapper.update(null,
                new LambdaUpdateWrapper<VideoEntity>()
                        .eq(VideoEntity::getId, videoId)
                        .setSql("danmaku_count = danmaku_count + 1"));

        log.info("发送弹幕成功，danmakuId={}, videoId={}, userId={}",
                entity.getId(), videoId, entity.getUserId());

        // 5. 组装返回
        VideoEntity latest = videoMapper.selectById(videoId);
        DanmakuCreateVO vo = new DanmakuCreateVO();
        vo.setId(entity.getId());
        vo.setDanmakuCount(latest.getDanmakuCount());
        return Result.ok(vo);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Result<Void> delete(Long videoId, Long danmakuId) {
        // 1. 查弹幕，逻辑删除的记录由 @TableLogic 自动过滤
        DanmakuEntity entity = danmakuMapper.selectById(danmakuId);
        if (entity == null || !videoId.equals(entity.getVideoId())) {
            throw new BusinessException(ResultCode.DANMAKU_NOT_FOUND);
        }

        // 2. 只能删自己的弹幕
        Long userId = StpUtil.getLoginIdAsLong();
        if (!userId.equals(entity.getUserId())) {
            throw new BusinessException(ResultCode.FORBIDDEN);
        }

        // 3. 逻辑删除
        danmakuMapper.deleteById(danmakuId);

        // 4. 视频弹幕数原子 -1，GREATEST 防止减为负数
        videoMapper.update(null,
                new LambdaUpdateWrapper<VideoEntity>()
                        .eq(VideoEntity::getId, videoId)
                        .setSql("danmaku_count = GREATEST(danmaku_count - 1, 0)"));

        log.info("删除弹幕成功，danmakuId={}, videoId={}, userId={}", danmakuId, videoId, userId);
        return Result.ok();
    }

    /**
     * 校验视频存在且已发布，返回视频实体。
     */
    private VideoEntity checkVideo(Long videoId) {
        VideoEntity video = videoMapper.selectById(videoId);
        if (video == null || video.getStatus() == null || video.getStatus() != 1) {
            throw new BusinessException(ResultCode.VIDEO_NOT_FOUND);
        }
        return video;
    }

    private DanmakuVO toVO(DanmakuEntity entity) {
        DanmakuVO vo = new DanmakuVO();
        vo.setId(entity.getId());
        vo.setTime(entity.getTime());
        vo.setContent(entity.getContent());
        vo.setColor(entity.getColor());
        vo.setType(entity.getType());
        return vo;
    }
}
