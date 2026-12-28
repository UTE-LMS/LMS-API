package com.hcmute.lms.lmsapi.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.PropertySource;

/**
 * Nạp giới hạn dung lượng tải tệp mặc định đi kèm mã nguồn (TD-39). {@code @PropertySource} có độ
 * ưu tiên thấp hơn biến môi trường và {@code application.properties}, nên cả hai vẫn ghi đè được.
 */
@Configuration(proxyBeanMethods = false)
@PropertySource("classpath:upload-defaults.properties")
public class UploadLimitConfig {}
