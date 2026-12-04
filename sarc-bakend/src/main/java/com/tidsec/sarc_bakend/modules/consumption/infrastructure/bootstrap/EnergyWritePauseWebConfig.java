package com.tidsec.sarc_bakend.modules.consumption.infrastructure.bootstrap;

import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import com.tidsec.sarc_bakend.modules.consumption.application.service.EnergyWritePause;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

@Configuration
class EnergyWritePauseWebConfig implements WebMvcConfigurer {
	private final EnergyWritePause pause;
	EnergyWritePauseWebConfig(EnergyWritePause pause) { this.pause = pause; }
	@Override public void addInterceptors(InterceptorRegistry registry) {
		registry.addInterceptor(new HandlerInterceptor() {
			@Override public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
				if (java.util.Set.of("POST", "PUT", "PATCH", "DELETE").contains(request.getMethod())) pause.requireAllowed();
				return true;
			}
		}).addPathPatterns("/api/v1/energy/imports", "/api/v1/energy/imports/**",
				"/api/v1/energy/sessions", "/api/v1/energy/sessions/**", "/api/v1/energy/physical-reviews/**");
	}
}
