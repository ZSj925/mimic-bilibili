package zsj.bilibilivideo.pojo.vo;

import lombok.Data;

import java.util.ArrayList;
import java.util.List;

/**
 * 分区树节点。
 */
@Data
public class categoryVO {

    /**
     * 分区 id
     */
    private Integer id;

    /**
     * 分区名
     */
    private String name;

    /**
     * 子分区，叶子节点为空数组（构造时就初始化，避免序列化成 null）
     */
    private List<categoryVO> children = new ArrayList<>();
}
