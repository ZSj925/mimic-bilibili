package zsj.bilibiliuser.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;
import zsj.bilibiliuser.pojo.entity.UserEntity;

/**
 * 用户持久层。
 * 继承 BaseMapper 后可直接使用 insert / selectById / selectOne / exists 等通用方法，
 * 单表条件查询不需要再写 XML。
 */
@Mapper
public interface UserMapper extends BaseMapper<UserEntity> {

}
