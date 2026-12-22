package zsj.bilibilivideo.pojo.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 编辑视频接收的参数。
 *
 * <p>只允许修改标题、封面、简介和分区；视频地址、时长、作者和计数不允许通过编辑接口修改。</p>
 */
@Data
public class VideoUpdateDTO {

    /**
     * 标题
     */
    @NotBlank(message = "标题不能为空")
    @Size(min = 1, max = 80, message = "标题长度需在 1-80 字之间")
    private String title;

    /**
     * 封面地址，必须是本站 OSS 上传返回的地址
     */
    @NotBlank(message = "封面地址不能为空")
    @Size(max = 512, message = "封面地址最长 512 位")
    private String coverUrl;

    /**
     * 简介，默认空串
     */
    @Size(max = 2000, message = "简介最长 2000 字")
    private String description;

    /**
     * 分区 ID，必须是启用的叶子分区
     */
    @NotNull(message = "请选择分区")
    private Integer categoryId;
}
