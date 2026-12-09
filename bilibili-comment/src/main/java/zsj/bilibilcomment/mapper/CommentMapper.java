package zsj.bilibilcomment.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;
import zsj.bilibilcomment.pojo.entity.CommentEntity;

/**
 * 评论持久层。
 */
@Mapper
public interface CommentMapper extends BaseMapper<CommentEntity> {

}
