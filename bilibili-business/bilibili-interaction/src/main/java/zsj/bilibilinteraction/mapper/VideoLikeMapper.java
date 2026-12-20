package zsj.bilibilinteraction.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;
import zsj.bilibilinteraction.pojo.entity.VideoLikeEntity;

/**
 * 视频点赞持久层。
 */
@Mapper
public interface VideoLikeMapper extends BaseMapper<VideoLikeEntity> {

}
