package zsj.bilibilivideo.service;

import zsj.bilibilicommon.result.PageVO;
import zsj.bilibilicommon.result.Result;
import zsj.bilibilivideo.pojo.dto.VideoCreateDTO;
import zsj.bilibilivideo.pojo.dto.VideoListDTO;
import zsj.bilibilivideo.pojo.dto.VideoUpdateDTO;
import zsj.bilibilivideo.pojo.vo.VideoCardVO;
import zsj.bilibilivideo.pojo.vo.VideoDetailVO;
import zsj.bilibilivideo.pojo.vo.VideoIdVO;
import zsj.bilibilivideo.pojo.vo.categoryVO;

import java.util.List;

public interface VideoService {
    /**
     * 视频列表
     *
     * @param query
     * @return
     */
    Result<PageVO<VideoCardVO>> list(VideoListDTO query);

    /**
     * 分区列表
     *
     * @return
     */
    List<categoryVO> categoryList();

    /**
     * 投稿
     *
     * @param dto 投稿参数
     * @return 新视频 ID
     */
    Result<VideoIdVO> create(VideoCreateDTO dto);

    /**
     * 视频详情，同时播放量 +1
     *
     * @param id 视频 ID
     * @return 视频详情
     */
    Result<VideoDetailVO> detail(Long id);

    /**
     * 获取自己的视频编辑信息，不增加播放量
     *
     * @param id 视频 ID
     * @return 视频详情
     */
    Result<VideoDetailVO> getForEdit(Long id);

    /**
     * 编辑自己的视频
     *
     * @param id  视频 ID
     * @param dto 编辑参数
     * @return 更新后的视频详情
     */
    Result<VideoDetailVO> update(Long id, VideoUpdateDTO dto);

    /**
     * 删除视频
     * @param id
     * @return
     */
    Result<Void> delete(Long id);
}
