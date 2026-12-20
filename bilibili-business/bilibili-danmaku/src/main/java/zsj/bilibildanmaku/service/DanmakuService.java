package zsj.bilibildanmaku.service;

import zsj.bilibilicommon.result.Result;
import zsj.bilibildanmaku.pojo.dto.DanmakuCreateDTO;
import zsj.bilibildanmaku.pojo.dto.DanmakuQueryDTO;
import zsj.bilibildanmaku.pojo.vo.DanmakuCreateVO;
import zsj.bilibildanmaku.pojo.vo.DanmakuVO;

import java.util.List;

/**
 * 弹幕服务：拉取、发送、删除。
 */
public interface DanmakuService {

    /**
     * 拉取某视频的弹幕，可按时间片过滤。
     *
     * @param videoId 视频 ID
     * @param query   时间片参数，可为空
     * @return 弹幕列表，无数据时为空数组
     */
    Result<List<DanmakuVO>> list(Long videoId, DanmakuQueryDTO query);

    /**
     * 发送弹幕。
     *
     * @param videoId 视频 ID
     * @param dto     弹幕内容
     * @return 新弹幕 ID 与视频最新弹幕数
     */
    Result<DanmakuCreateVO> create(Long videoId, DanmakuCreateDTO dto);

    /**
     * 删除自己的弹幕（逻辑删除）。
     *
     * @param videoId   视频 ID
     * @param danmakuId 弹幕 ID
     * @return 无数据
     */
    Result<Void> delete(Long videoId, Long danmakuId);
}
