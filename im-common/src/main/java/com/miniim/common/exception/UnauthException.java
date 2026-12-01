package com.miniim.common.exception;

import com.miniim.common.BizException;
import com.miniim.common.ErrorCode;

/**
 * 未登录/Token 无效，由 JwtInterceptor 抛出，GlobalExceptionHandler 统一处理。
 */
public class UnauthException extends BizException {

    public UnauthException() {
        super(ErrorCode.USER_NOT_LOGIN);
    }
}
