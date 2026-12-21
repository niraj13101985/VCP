package com.vcp.localauth.security;

import com.vcp.localauth.common.ApiResponse;
import com.vcp.localauth.packages.PackageAssigneeService;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.reflect.MethodSignature;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

/**
 * AOP aspect that enforces RBAC permission checks on controller methods
 * annotated with {@link RequirePermission}.
 *
 * <p>The aspect uses {@code @Around} advice to intercept the annotated method
 * <b>before</b> it executes. It extracts the current user's role from the
 * {@link SecurityContextHolder} (via the {@link JwtAuthenticationToken} →
 * {@link AuthenticatedUser} chain) and delegates to {@link RbacService} to
 * determine whether the role is allowed for the requested permission key.</p>
 *
 * <p>If the role is not allowed, the call can still go through for the <b>assignee</b> of a DDP
 * (see {@link RequirePermission#assigneePermissions()}).</p>
 *
 * <p>If permission is denied, the method is never invoked and a
 * {@code 403 Forbidden} {@link ResponseEntity} with
 * {@code ApiResponse.error("Forbidden: insufficient permissions")} is returned
 * directly to the caller.</p>
 *
 * <p><b>Validates: Requirements 9.4, 12.2</b></p>
 */
@Aspect
@Component
public class RequirePermissionAspect {

    private static final Logger log = LoggerFactory.getLogger(RequirePermissionAspect.class);

    private final RbacService rbacService;
    private final PackageAssigneeService assigneeService;

    public RequirePermissionAspect(RbacService rbacService, PackageAssigneeService assigneeService) {
        this.rbacService = rbacService;
        this.assigneeService = assigneeService;
    }

    /**
     * Around advice that intercepts any method annotated with
     * {@link RequirePermission}. Checks whether the authenticated user's role
     * has the required permission before allowing the method to proceed.
     *
     * @param joinPoint        the intercepted method call
     * @param requirePermission the annotation instance carrying the permission key
     * @return the original method's return value if permitted, or a 403 ResponseEntity
     * @throws Throwable if the target method throws
     */
    @Around("@annotation(requirePermission)")
    public Object checkPermission(ProceedingJoinPoint joinPoint,
                                  RequirePermission requirePermission) throws Throwable {

        String permissionKey = requirePermission.value();

        // Extract the authenticated user from SecurityContext
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();

        if (authentication == null || !(authentication.getPrincipal() instanceof AuthenticatedUser)) {
            log.warn("RBAC check for '{}' — no authenticated user in SecurityContext", permissionKey);
            return ResponseEntity.status(HttpStatus.FORBIDDEN)
                    .body(ApiResponse.error("Forbidden: insufficient permissions"));
        }

        AuthenticatedUser user = (AuthenticatedUser) authentication.getPrincipal();
        String role = user.getRole();

        if (!rbacService.hasPermission(role, permissionKey)) {
            // The assignee of the DDP (Draft / In Work) may pass when an assignee permission is enabled
            if (assigneeAllows(joinPoint, requirePermission, user)) {
                log.debug("RBAC granted: user '{}' is the assignee of the package for '{}'", user.getUsername(), permissionKey);
                return joinPoint.proceed();
            }
            log.info("RBAC denied: user '{}' (role={}) lacks permission '{}'",
                    user.getUsername(), role, permissionKey);
            return ResponseEntity.status(HttpStatus.FORBIDDEN)
                    .body(ApiResponse.error("Forbidden: insufficient permissions"));
        }

        log.debug("RBAC granted: user '{}' (role={}) has permission '{}'",
                user.getUsername(), role, permissionKey);

        return joinPoint.proceed();
    }

    /** True when the caller is the assignee of the package in the call and an assignee permission is enabled. */
    private boolean assigneeAllows(ProceedingJoinPoint jp, RequirePermission rp, AuthenticatedUser user) {
        String[] keys = rp.assigneePermissions();
        if (keys.length == 0) return false;
        try {
            MethodSignature sig = (MethodSignature) jp.getSignature();
            String[] names = sig.getParameterNames();
            Object[] args = jp.getArgs();
            if (names == null) return false;
            for (int i = 0; i < names.length; i++) {
                if (names[i].equals(rp.packageIdParam()) && args[i] != null) {
                    String pkgId = assigneeService.packageIdFor(rp.idKind(), args[i].toString());
                    return pkgId != null && assigneeService.canAssigneeAct(pkgId, user, keys);
                }
            }
        } catch (Exception e) {
            log.debug("Assignee check failed: {}", e.getMessage());
        }
        return false;
    }
}
