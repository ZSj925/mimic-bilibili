package zsj.bilibilinteraction.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import zsj.bilibilinteraction.pojo.entity.VideoFavoriteEntity;
import zsj.bilibilinteraction.pojo.vo.FavoriteVideoRow;

/**
 * 视频收藏持久层。
 */
@Mapper
public interface VideoFavoriteMapper extends BaseMapper<VideoFavoriteEntity> {

    /**
     * 分页查询某用户收藏的已发布视频，按收藏时间倒序。
     *
     * @param page   分页参数
     * @param userId 收藏人 ID
     * @return 视频与作者 ID 的联表查询行
     */
    IPage<FavoriteVideoRow> selectFavoritePage(IPage<FavoriteVideoRow> page,
                                               @Param("userId") Long userId);
}
