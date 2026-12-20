package zsj.bilibilinteraction.pojo.vo;

import lombok.Data;

/**
 * 投币结果。
 */
@Data
public class CoinVO {

    /**
     * 当前用户是否已对该视频投过币
     */
    private Boolean coined;

    /**
     * 视频收到的硬币总数（最新值）
     */
    private Integer coinCount;

    /**
     * 当前用户对该视频累计投币数
     */
    private Integer myCoinCount;

    /**
     * 当前用户剩余硬币余额
     */
    private Integer remainCoin;
}
