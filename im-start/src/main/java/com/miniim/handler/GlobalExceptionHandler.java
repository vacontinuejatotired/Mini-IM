package com.miniim.handler;

import com.miniim.common.BizException;
import com.miniim.common.Result;
import com.miniim.common.exception.UnauthException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler {

    /** 未认证/Token 无效 */
    @ExceptionHandler(UnauthException.class)
    @ResponseStatus(HttpStatus.UNAUTHORIZED)
    public Result<?> handleUnauth(UnauthException e) {
        return Result.fail(e.getCode(), e.getMessage());
    }

    /** 业务异常 */
    @ExceptionHandler(BizException.class)
    public Result<?> handleBizException(BizException e) {
        log.warn("BizException [{}] {}", e.getCode(), e.getMessage());
        return Result.fail(e.getCode(), e.getMessage());
    }

    /** 参数校验失败 */
    @ExceptionHandler({MissingServletRequestParameterException.class,
                        MethodArgumentTypeMismatchException.class,
                        IllegalArgumentException.class})
    public Result<?> handleParamException(Exception e) {
        log.warn("Param error: {}", e.getMessage());
        return Result.fail(1001, "参数无效: " + e.getMessage());
    }

    /** 兜底：未预期的异常 */
    @ExceptionHandler(Exception.class)
    @ResponseStatus(HttpStatus.INTERNAL_SERVER_ERROR)
    public Result<?> handleUnknownException(Exception e) {
        log.error("Unknown error: {}", e.getMessage(), e);
        return Result.fail(1000, "系统内部错误");
    }
}
