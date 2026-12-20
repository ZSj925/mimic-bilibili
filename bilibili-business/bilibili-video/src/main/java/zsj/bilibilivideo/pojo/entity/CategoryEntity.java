package zsj.bilibilivideo.pojo.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

/**
 * 分区实体，对应数据库 bilibili.category 表。
 *
 * <p>分区属于配置数据，id 由人工指定（种子数据固定），
 * 所以主键策略是 {@link IdType#INPUT}，不能用雪花（int 存不下）也不能自增（会打乱固定 id）。</p>
 */
@Data
@TableName("category")
public class CategoryEntity {

    /**
     * 分区 id，手动指定
     */
    @TableId(type = IdType.INPUT)
    private Integer id;

    /**
     * 父分区 id，一级分区为 0
     */
    private Integer parentId;

    /**
     * 分区名字
     */
    private String name;

    /**
     * 排序，升序
     */
    private Integer sort;

    /**
     * 状态：0 停用，1 启用
     */
    private Integer status;
}
