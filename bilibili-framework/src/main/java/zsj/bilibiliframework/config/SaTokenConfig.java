package zsj.bilibiliframework.config;

import cn.dev33.satoken.context.SaHolder;
import cn.dev33.satoken.interceptor.SaInterceptor;
import cn.dev33.satoken.stp.StpUtil;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.HandlerMapping;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import java.util.Set;

/**
 * 注册Sa-Token拦截器
 */

@Configuration
public class SaTokenConfig implements WebMvcConfigurer {

    // 只按 MVC 实际选中的 GET 路由模板放行。/users/me 和同路径的写操作仍需登录。
    private static final Set<String> PUBLIC_READS = Set.of(
            "/categories", "/videos", "/videos/{id}", "/users/{id}",
            "/videos/{id}/comments", "/videos/{id}/danmaku");

    private boolean isPublicRead(HttpServletRequest request) {
        Object route = request.getAttribute(HandlerMapping.BEST_MATCHING_PATTERN_ATTRIBUTE);
        return "GET".equals(request.getMethod()) && route instanceof String path && PUBLIC_READS.contains(path);
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(new SaInterceptor(handler -> {
                    if (!isPublicRead((HttpServletRequest) SaHolder.getRequest().getSource())) {
                        StpUtil.checkLogin();
                    }
                }))
                .addPathPatterns("/**") //拦截的路径
                .excludePathPatterns("/auth/login", "/auth/register", "/auth/isLogin", "/error")    //排除的路径
                .order(1);  //多拦截器时执行的顺序
    }
}
