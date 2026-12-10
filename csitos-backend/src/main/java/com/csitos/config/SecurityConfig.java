
package com.csitos.config;

import com.csitos.auth.filter.JwtAuthenticationFilter;
import jakarta.servlet.DispatcherType;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.security.web.authentication.HttpStatusEntryPoint;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import java.util.List;

@Configuration
public class SecurityConfig {

    private final JwtAuthenticationFilter jwtAuthenticationFilter;

    @Value("${app.cors.allowed-origins:http://localhost:5173,https://csitos-frontend.vercel.app}")
    private List<String> allowedOrigins;

    public SecurityConfig(JwtAuthenticationFilter jwtAuthenticationFilter) {
        this.jwtAuthenticationFilter = jwtAuthenticationFilter;
    }

    @Bean
    public FilterRegistrationBean<JwtAuthenticationFilter> jwtFilterServletRegistration(
            JwtAuthenticationFilter filter
    ) {
        FilterRegistrationBean<JwtAuthenticationFilter> registration =
                new FilterRegistrationBean<>(filter);
        registration.setEnabled(false);
        return registration;
    }

    @Bean
    public CorsConfigurationSource corsConfigurationSource() {
        CorsConfiguration configuration = new CorsConfiguration();

        List<String> origins = new java.util.ArrayList<>();
        if (allowedOrigins != null) {
            for (String origin : allowedOrigins) {
                if (origin != null && !origin.isBlank()) {
                    origins.add(origin.trim().replaceAll("/+$", ""));
                }
            }
        }
        if (!origins.contains("https://csitos-frontend.vercel.app")) {
            origins.add("https://csitos-frontend.vercel.app");
        }
        configuration.setAllowedOrigins(origins);

        configuration.setAllowedMethods(List.of(
                HttpMethod.GET.name(),
                HttpMethod.POST.name(),
                HttpMethod.PUT.name(),
                HttpMethod.PATCH.name(),
                HttpMethod.DELETE.name(),
                HttpMethod.HEAD.name(),
                HttpMethod.OPTIONS.name()
        ));

        configuration.setAllowedHeaders(List.of(
                "Authorization",
                "Content-Type",
                "Accept"
        ));
        configuration.setExposedHeaders(List.of("X-CSITOS-Auth-Invalid"));

        configuration.setAllowCredentials(false);

        UrlBasedCorsConfigurationSource source =
                new UrlBasedCorsConfigurationSource();

        source.registerCorsConfiguration("/**", configuration);

        return source;
    }

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http)
            throws Exception {

        http
            .cors(cors -> {})
            .csrf(AbstractHttpConfigurer::disable)

            .sessionManagement(session -> session
                    .sessionCreationPolicy(SessionCreationPolicy.STATELESS))

            .exceptionHandling(exceptions -> exceptions
                    .authenticationEntryPoint(new HttpStatusEntryPoint(HttpStatus.UNAUTHORIZED))
                    .accessDeniedHandler((request, response, accessDeniedException) ->
                            response.sendError(HttpServletResponse.SC_FORBIDDEN, "Access Denied")))

            .authorizeHttpRequests(auth -> auth

                .requestMatchers(HttpMethod.OPTIONS, "/**").permitAll()
                .dispatcherTypeMatchers(DispatcherType.ERROR).permitAll()
                .requestMatchers("/error").permitAll()

                // Authentication
                .requestMatchers(
                        "/api/auth/register",
                        "/api/auth/login"
                ).permitAll()

                .requestMatchers("/api/admin/provisioning/**")
                    .hasRole("ADMIN")

                // CLASS AND STUDENT MANAGEMENT
                .requestMatchers(HttpMethod.GET, "/api/classes/students/me")
                    .hasRole("STUDENT")
                .requestMatchers(HttpMethod.GET, "/api/classes/mine", "/api/classes/*/students", "/api/classes")
                    .hasAnyRole("ADMIN", "FACULTY")
                .requestMatchers(HttpMethod.POST, "/api/classes/bulk-import", "/api/classes/bulk-import-file", "/api/classes/students/*/transfer/*")
                    .hasRole("ADMIN")
                .requestMatchers(HttpMethod.POST, "/api/classes")
                    .hasRole("ADMIN")
                .requestMatchers(HttpMethod.PUT, "/api/classes/*")
                    .hasRole("ADMIN")
                .requestMatchers("/api/classes/**")
                    .denyAll()


                // STUDENT MANAGEMENT
                .requestMatchers(HttpMethod.GET, "/api/students/me")
                    .hasRole("STUDENT")

                .requestMatchers(HttpMethod.GET,
                        "/api/students",
                        "/api/students/**")
                    .hasRole("ADMIN")

                .requestMatchers(HttpMethod.HEAD,
                        "/api/students",
                        "/api/students/**")
                    .hasRole("ADMIN")

                .requestMatchers(HttpMethod.POST,
                        "/api/students",
                        "/api/students/**")
                    .hasRole("ADMIN")

                .requestMatchers(HttpMethod.PUT,
                        "/api/students",
                        "/api/students/**")
                    .hasRole("ADMIN")

                .requestMatchers(HttpMethod.DELETE,
                        "/api/students",
                        "/api/students/**")
                    .hasRole("ADMIN")

                .requestMatchers(
                        "/api/students",
                        "/api/students/**")
                    .denyAll()


                // FACULTY MANAGEMENT
                .requestMatchers(HttpMethod.GET, "/api/faculty/me")
                    .hasRole("FACULTY")

                .requestMatchers(HttpMethod.GET,
                        "/api/faculty")
                    .hasRole("ADMIN")

                .requestMatchers(HttpMethod.GET, "/api/faculty/*")
                    .hasAnyRole("ADMIN", "FACULTY")

                .requestMatchers(HttpMethod.HEAD,
                        "/api/faculty")
                    .hasRole("ADMIN")

                .requestMatchers(HttpMethod.HEAD, "/api/faculty/*")
                    .hasAnyRole("ADMIN", "FACULTY")

                .requestMatchers(HttpMethod.POST,
                        "/api/faculty",
                        "/api/faculty/**")
                    .hasRole("ADMIN")

                .requestMatchers(HttpMethod.PUT,
                        "/api/faculty",
                        "/api/faculty/**")
                    .hasRole("ADMIN")

                .requestMatchers(HttpMethod.DELETE,
                        "/api/faculty",
                        "/api/faculty/**")
                    .hasRole("ADMIN")

                .requestMatchers(
                        "/api/faculty",
                        "/api/faculty/**")
                    .denyAll()


                // SUBJECT MANAGEMENT
                .requestMatchers(HttpMethod.GET,
                        "/api/subjects",
                        "/api/subjects/**")
                    .hasAnyRole("ADMIN", "FACULTY", "STUDENT")

                .requestMatchers(HttpMethod.HEAD,
                        "/api/subjects",
                        "/api/subjects/**")
                    .hasAnyRole("ADMIN", "FACULTY", "STUDENT")

                .requestMatchers(HttpMethod.POST,
                        "/api/subjects",
                        "/api/subjects/**")
                    .hasRole("ADMIN")

                .requestMatchers(HttpMethod.PUT,
                        "/api/subjects",
                        "/api/subjects/**")
                    .hasRole("ADMIN")

                .requestMatchers(HttpMethod.PATCH,
                        "/api/subjects/*/status")
                    .hasRole("ADMIN")

                .requestMatchers(HttpMethod.DELETE,
                        "/api/subjects",
                        "/api/subjects/**")
                    .hasRole("ADMIN")

                .requestMatchers(
                        "/api/subjects",
                        "/api/subjects/**")
                    .denyAll()


                // FACULTY-SUBJECT ASSIGNMENTS
                .requestMatchers(HttpMethod.GET,
                        "/api/faculty-subjects")
                    .hasRole("ADMIN")

                .requestMatchers(HttpMethod.HEAD,
                        "/api/faculty-subjects")
                    .hasRole("ADMIN")

                .requestMatchers(HttpMethod.GET,
                        "/api/faculty-subjects/**")
                    .hasAnyRole("ADMIN", "FACULTY")

                .requestMatchers(HttpMethod.HEAD,
                        "/api/faculty-subjects/**")
                    .hasAnyRole("ADMIN", "FACULTY")

                .requestMatchers(HttpMethod.POST,
                        "/api/faculty-subjects",
                        "/api/faculty-subjects/**")
                    .hasRole("ADMIN")

                .requestMatchers(HttpMethod.DELETE,
                        "/api/faculty-subjects",
                        "/api/faculty-subjects/**")
                    .hasRole("ADMIN")

                .requestMatchers(
                        "/api/faculty-subjects",
                        "/api/faculty-subjects/**")
                    .denyAll()


                // STUDENT-SEMESTER ASSIGNMENTS
                .requestMatchers(HttpMethod.GET,
                        "/api/student-semesters")
                    .hasRole("ADMIN")

                .requestMatchers(HttpMethod.HEAD,
                        "/api/student-semesters")
                    .hasRole("ADMIN")

                .requestMatchers(HttpMethod.GET,
                        "/api/student-semesters/*",
                        "/api/student-semesters/student/**",
                        "/api/student-semesters/academic-year/**",
                        "/api/student-semesters/semester/**")
                    .hasAnyRole("ADMIN", "STUDENT")

                .requestMatchers(HttpMethod.HEAD,
                        "/api/student-semesters/*",
                        "/api/student-semesters/student/**",
                        "/api/student-semesters/academic-year/**",
                        "/api/student-semesters/semester/**")
                    .hasAnyRole("ADMIN", "STUDENT")

                .requestMatchers(HttpMethod.POST,
                        "/api/student-semesters",
                        "/api/student-semesters/student/*/promote")
                    .hasRole("ADMIN")

                .requestMatchers(HttpMethod.PATCH,
                        "/api/student-semesters/*/status")
                    .hasRole("ADMIN")

                .requestMatchers(HttpMethod.DELETE,
                        "/api/student-semesters/*")
                    .hasRole("ADMIN")

                .requestMatchers(
                        "/api/student-semesters",
                        "/api/student-semesters/**")
                    .denyAll()


                // ATTENDANCE SESSION MANAGEMENT
                .requestMatchers(HttpMethod.POST, "/api/attendance/mark")
                    .hasRole("STUDENT")

                .requestMatchers(HttpMethod.GET,
                        "/api/attendance/sessions",
                        "/api/attendance/sessions/**")
                    .hasAnyRole("ADMIN", "FACULTY")

                .requestMatchers(HttpMethod.GET, "/api/attendance/eligible-count/**")
                    .hasAnyRole("ADMIN", "FACULTY")

                .requestMatchers(HttpMethod.HEAD,
                        "/api/attendance/sessions",
                        "/api/attendance/sessions/**")
                    .hasAnyRole("ADMIN", "FACULTY")

                .requestMatchers(HttpMethod.POST,
                        "/api/attendance/sessions",
                        "/api/attendance/sessions/**")
                    .hasAnyRole("ADMIN", "FACULTY")

                .requestMatchers(HttpMethod.PATCH,
                        "/api/attendance/sessions/**")
                    .hasAnyRole("ADMIN", "FACULTY")


                // ATTENDANCE RECORDS
                .requestMatchers(HttpMethod.POST,
                        "/api/attendance/sessions/*/records",
                        "/api/attendance/sessions/*/records/bulk")
                    .hasAnyRole("ADMIN", "FACULTY")

                .requestMatchers(HttpMethod.GET,
                        "/api/attendance/sessions/*/records")
                    .hasAnyRole("ADMIN", "FACULTY")

                .requestMatchers(HttpMethod.PUT,
                        "/api/attendance/records/**")
                    .hasAnyRole("ADMIN", "FACULTY")


                // STUDENT ATTENDANCE
                .requestMatchers(HttpMethod.GET,
                        "/api/attendance/students/**")
                    .hasAnyRole("ADMIN", "STUDENT")

                .requestMatchers(HttpMethod.HEAD,
                        "/api/attendance/students/**")
                    .hasAnyRole("ADMIN", "STUDENT")


                // SUBJECT ATTENDANCE REPORTS
                .requestMatchers(HttpMethod.GET, "/api/attendance/threshold")
                    .hasAnyRole("ADMIN", "FACULTY", "STUDENT")

                .requestMatchers(HttpMethod.PATCH, "/api/attendance/threshold")
                    .hasRole("ADMIN")

                .requestMatchers(HttpMethod.GET,
                        "/api/attendance/subjects/**")
                    .hasAnyRole("ADMIN", "FACULTY")


                // DENY UNSUPPORTED ATTENDANCE METHODS
                .requestMatchers(
                        "/api/attendance",
                        "/api/attendance/**")
                    .denyAll()


                // INTERNAL ASSESSMENTS
                .requestMatchers(HttpMethod.GET, "/api/assessments/*/marks", "/api/assessments/reports")
                    .hasRole("FACULTY")

                .requestMatchers(HttpMethod.GET,
                        "/api/assessments", "/api/assessments/*/students", "/api/assessments/**")
                    .hasAnyRole("ADMIN", "FACULTY")

                .requestMatchers(HttpMethod.POST, "/api/assessments/*/marks")
                    .hasRole("FACULTY")

                .requestMatchers(HttpMethod.POST, "/api/assessments")
                    .hasAnyRole("ADMIN", "FACULTY")

                .requestMatchers(HttpMethod.PATCH, "/api/assessments/*/publication")
                    .hasRole("FACULTY")

                .requestMatchers("/api/assessments", "/api/assessments/**")
                    .denyAll()

                .requestMatchers(HttpMethod.GET, "/api/student/internal-marks")
                    .hasRole("STUDENT")

                .requestMatchers("/api/student/internal-marks", "/api/student/internal-marks/**")
                    .denyAll()


                // TIMETABLE & LAB ALLOCATION
                .requestMatchers("/api/notifications/**")
                    .hasAnyRole("ADMIN", "FACULTY", "STUDENT")
                .requestMatchers("/api/timetable/admin/**")
                    .hasRole("ADMIN")
                .requestMatchers("/api/timetable/uploads/**")
                    .hasRole("ADMIN")
                .requestMatchers(HttpMethod.GET, "/api/labs", "/api/labs/**")
                    .hasAnyRole("ADMIN", "FACULTY", "STUDENT")
                .requestMatchers(HttpMethod.POST, "/api/labs/**", "/api/labs")
                    .hasRole("ADMIN")
                .requestMatchers(HttpMethod.PUT, "/api/labs/**")
                    .hasRole("ADMIN")
                .requestMatchers(HttpMethod.DELETE, "/api/labs/**")
                    .hasRole("ADMIN")
                .requestMatchers("/api/labs/**")
                    .denyAll()
                .requestMatchers(HttpMethod.GET, "/api/timetable/availability/mine", "/api/timetable/substitutions/mine")
                    .hasRole("FACULTY")
                .requestMatchers(HttpMethod.GET, "/api/timetable/substitutions/candidates")
                    .hasRole("FACULTY")
                .requestMatchers(HttpMethod.GET, "/api/timetable/substitutions")
                    .hasRole("ADMIN")
                .requestMatchers(HttpMethod.GET, "/api/timetable/students/me/updates")
                    .hasRole("STUDENT")
                .requestMatchers(HttpMethod.POST, "/api/timetable/*/availability")
                    .hasRole("FACULTY")
                .requestMatchers(HttpMethod.POST, "/api/timetable/drafts", "/api/timetable/validate")
                    .hasRole("ADMIN")
                .requestMatchers(HttpMethod.PATCH, "/api/timetable/*/publication", "/api/timetable/publish-drafts")
                    .hasRole("ADMIN")
                .requestMatchers(HttpMethod.PUT, "/api/timetable/substitutions/*/decision")
                    .hasRole("FACULTY")
                .requestMatchers(HttpMethod.GET, "/api/timetable/mine")
                    .hasRole("FACULTY")
                .requestMatchers(HttpMethod.GET, "/api/timetable/students/me")
                    .hasRole("STUDENT")
                .requestMatchers(HttpMethod.GET, "/api/timetable", "/api/timetable/labs", "/api/timetable/*")
                    .hasAnyRole("ADMIN", "FACULTY")
                .requestMatchers(HttpMethod.POST, "/api/timetable")
                    .hasRole("ADMIN")
                .requestMatchers(HttpMethod.PUT, "/api/timetable/*")
                    .hasRole("ADMIN")
                .requestMatchers(HttpMethod.DELETE, "/api/timetable/*")
                    .hasRole("ADMIN")
                .requestMatchers("/api/timetable", "/api/timetable/**")
                    .denyAll()

                // SMART ASSISTANT
                .requestMatchers("/api/assistant/**")
                    .hasAnyRole("ADMIN", "FACULTY", "STUDENT")


                // ALL OTHER REQUESTS
                .anyRequest().authenticated()
            )

            .httpBasic(AbstractHttpConfigurer::disable)
            .formLogin(AbstractHttpConfigurer::disable)

            .addFilterBefore(
                    jwtAuthenticationFilter,
                    UsernamePasswordAuthenticationFilter.class
            );

        return http.build();
    }
}
