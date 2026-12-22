package zsj.bilibilinteraction.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import zsj.bilibilinteraction.pojo.entity.WatchHistoryEntity;
import zsj.bilibilinteraction.pojo.vo.HistoryVideoRow;

import java.time.LocalDateTime;

/**
 * 观看历史持久层。
 */
@Mapper
public interface WatchHistoryMapper extends BaseMapper<WatchHistoryEntity> {

    /**
     * 新增或更新一条观看历史（按 user_id + video_id 唯一键）。
     *
     * @param id              新记录主键；冲突更新时忽略
     * @param userId          观看用户 ID
     * @param videoId         视频 ID
     * @param progressSeconds 观看进度（秒）
     * @param now             本次上报时间
     * @return 受影响行数
     */
    int upsertProgress(@Param("id") Long id,
                       @Param("userId") Long userId,
                       @Param("videoId") Long videoId,
                       @Param("progressSeconds") Integer progressSeconds,
                       @Param("now") LocalDateTime now);

    /**
     * 分页查询某用户的观看历史，按最近观看时间倒序。
     *
     * @param page   分页参数
     * @param userId 观看用户 ID
     * @return 视频与观看进度的联表查询行
     */
    IPage<HistoryVideoRow> selectHistoryPage(IPage<HistoryVideoRow> page,
                                             @Param("userId") Long userId);
}
