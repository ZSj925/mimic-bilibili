package zsj.bilibildanmaku.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;
import zsj.bilibildanmaku.pojo.entity.DanmakuEntity;

/**
 * 弹幕持久层。
 */
@Mapper
public interface DanmakuMapper extends BaseMapper<DanmakuEntity> {

}
