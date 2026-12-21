package com.vcp.localauth.security;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Marks a controller method as requiring a specific RBAC permission.
 *
 * <p>The {@link RequirePermissionAspect} intercepts calls to methods annotated
 * with {@code @RequirePermission} and delegates to {@link RbacService} to verify
 * that the authenticated user's role is allowed for the specified permission key.</p>
 *
 * <p>If the check fails, the aspect short-circuits the call and returns a
 * 403 Forbidden response.</p>
 *
 * <p>DDP endpoints can also let the <b>assignee</b> of a DDP through: when the role check fails and
 * {@link #assigneePermissions()} is set, the caller is allowed if they are the assignee (user or member of the
 * assignee user group) of the package named by the {@link #packageIdParam()} argument, the package is in Draft
 * or In Work, and at least one of the listed assignee permission keys is enabled in RBAC.</p>
 *
 * <p>Example usage:</p>
 * <pre>
 *   &#064;PostMapping
 *   &#064;RequirePermission("package.create")
 *   public ResponseEntity&lt;ApiResponse&lt;?&gt;&gt; createPackage(...) { ... }
 * </pre>
 *
 * <p><b>Validates: Requirements 9.4, 12.2</b></p>
 */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
public @interface RequirePermission {

    /** What the method argument named by {@link #packageIdParam()} holds. */
    enum IdKind { PACKAGE, CONTENT, FILE }

    /**
     * The permission key to check (e.g. "package.create", "supplier.delete").
     *
     * @return the permission key string
     */
    String value();

    /** RBAC keys (role "assignee") that let the assignee of the package use this endpoint. Empty = no assignee access. */
    String[] assigneePermissions() default {};

    /** Name of the method argument holding the package id (or content / file id, see {@link #idKind()}). */
    String packageIdParam() default "id";

    /** Kind of id held by {@link #packageIdParam()}. */
    IdKind idKind() default IdKind.PACKAGE;
}
