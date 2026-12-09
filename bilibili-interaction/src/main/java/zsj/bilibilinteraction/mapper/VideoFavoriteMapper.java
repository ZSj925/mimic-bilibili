package zsj.bilibilinteraction.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;
import zsj.bilibilinteraction.pojo.entity.VideoFavoriteEntity;

/**
 * 视频收藏持久层。
 */
@Mapper
public interface VideoFavoriteMapper extends BaseMapper<VideoFavoriteEntity> {

}
