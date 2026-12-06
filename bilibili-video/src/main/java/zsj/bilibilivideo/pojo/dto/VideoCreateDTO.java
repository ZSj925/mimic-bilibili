package zsj.bilibilivideo.pojo.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 投稿接收的参数。
 *
 * <p>userId 从 token 取，不接受前端传；各项计数由后端初始化。</p>
 */
@Data
public class VideoCreateDTO {

    /**
     * 标题
     */
    @NotBlank(message = "标题不能为空")
    @Size(min = 1, max = 80, message = "标题长度需在 1-80 字之间")
    private String title;

    /**
     * 上传接口返回的视频 URL
     */
    @NotBlank(message = "视频地址不能为空")
    @Size(max = 512, message = "视频地址最长 512 位")
    private String videoUrl;

    /**
     * 上传接口返回的封面 URL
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

    /**
     * 时长（秒），客户端提供
     */
    @NotNull(message = "时长不能为空")
    @Min(value = 1, message = "时长最小为 1 秒")
    @Max(value = 86400, message = "时长最大为 86400 秒")
    private Integer duration;
}
