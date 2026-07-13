package com.hmdp.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.slf4j.MDC;
import org.springframework.http.HttpStatus;

import com.fasterxml.jackson.annotation.JsonIgnore;

import java.util.List;

@Data
@NoArgsConstructor
public class Result {
    private Boolean success;
    private String errorMsg;
    private String errorCode;
    private String requestId;
    private Object data;
    private Long total;
    @JsonIgnore
    private HttpStatus httpStatus;

    public static Result ok(){
        return ok(null);
    }
    public static Result ok(Object data){
        return success(data, null);
    }
    public static Result ok(List<?> data, Long total){
        return success(data, total);
    }
    public static Result fail(String errorMsg){
        return error(HttpStatus.BAD_REQUEST, "BUSINESS_ERROR", errorMsg);
    }

    public static Result error(HttpStatus status, String errorCode, String errorMsg) {
        Result result = new Result();
        result.success = false;
        result.errorMsg = errorMsg;
        result.errorCode = errorCode;
        result.requestId = MDC.get("requestId");
        result.httpStatus = status;
        return result;
    }

    public static Result notFound(String message) {
        return error(HttpStatus.NOT_FOUND, "NOT_FOUND", message);
    }

    private static Result success(Object data, Long total) {
        Result result = new Result();
        result.success = true;
        result.data = data;
        result.total = total;
        result.requestId = MDC.get("requestId");
        result.httpStatus = HttpStatus.OK;
        return result;
    }
}
