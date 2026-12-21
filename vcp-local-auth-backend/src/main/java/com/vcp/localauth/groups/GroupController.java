package com.vcp.localauth.groups;

import com.vcp.localauth.common.ApiResponse;
import com.vcp.localauth.groups.dto.AddMembersRequest;
import com.vcp.localauth.groups.dto.CreateGroupRequest;
import com.vcp.localauth.program.ProgramContext;
import com.vcp.localauth.security.AuthenticatedUser;
import com.vcp.localauth.security.RequirePermission;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * REST controller for User Groups (Approval / Notify) and their members.
 *
 * <p>Every endpoint is scoped to the program selected in the app (header {@code X-Program-Id},
 * validated by {@link ProgramContext} incl. program membership). Users only see the groups of
 * that program. Only the group owner (creator) — or sysadmin — may edit, toggle, delete or
 * change the members of a group after it is created.
 *
 * <ul>
 *   <li>GET    /                     — groups of the current program (with CanEdit flag)</li>
 *   <li>GET    /type/:type           — active groups of the current program by type</li>
 *   <li>GET    /:id                  — single group with members</li>
 *   <li>GET    /:id/members          — members of a group</li>
 *   <li>POST   /                     — create group in the current program (group.create)</li>
 *   <li>PUT    /:id                  — update group (owner only)</li>
 *   <li>PUT    /:id/status           — toggle active/inactive (owner only)</li>
 *   <li>DELETE /:id                  — delete group (owner only)</li>
 *   <li>POST   /:id/members          — add member(s) (owner only)</li>
 *   <li>DELETE /members/:memberId    — remove a member (owner only)</li>
 * </ul>
 */
@Slf4j
@RestController
@RequestMapping("/api/local-auth/groups")
@RequiredArgsConstructor
public class GroupController {

    private final GroupService groupService;
    private final ProgramContext programContext;

    @GetMapping
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> listAll(
            @RequestHeader(value = ProgramContext.HEADER, required = false) String programHeader) {
        String programId = programContext.requireActive(programHeader);
        return ResponseEntity.ok(ApiResponse.success(groupService.listAll(programId, user())));
    }

    @GetMapping("/type/{type}")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> listByType(
            @PathVariable("type") String groupType,
            @RequestHeader(value = ProgramContext.HEADER, required = false) String programHeader) {
        String programId = programContext.requireActive(programHeader);
        return ResponseEntity.ok(ApiResponse.success(groupService.listByType(groupType, programId)));
    }

    @GetMapping("/{id}")
    public ResponseEntity<ApiResponse<Map<String, Object>>> getById(
            @PathVariable UUID id,
            @RequestHeader(value = ProgramContext.HEADER, required = false) String programHeader) {
        String programId = programContext.requireActive(programHeader);
        groupService.requireGroup(id, programId, user(), false);
        return ResponseEntity.ok(ApiResponse.success(groupService.getById(id)));
    }

    @GetMapping("/{id}/members")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> getMembers(
            @PathVariable UUID id,
            @RequestHeader(value = ProgramContext.HEADER, required = false) String programHeader) {
        String programId = programContext.requireActive(programHeader);
        groupService.requireGroup(id, programId, user(), false);
        return ResponseEntity.ok(ApiResponse.success(groupService.getMembers(id)));
    }

    @PostMapping
    @RequirePermission("group.create")
    public ResponseEntity<ApiResponse<Map<String, Object>>> createGroup(
            @Valid @RequestBody CreateGroupRequest req,
            @RequestHeader(value = ProgramContext.HEADER, required = false) String programHeader) {
        String programId = programContext.requireActive(programHeader);
        Map<String, Object> result = groupService.create(req, user(), programId);
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.success(result, "Group created"));
    }

    @PutMapping("/{id}")
    @RequirePermission("group.create")
    public ResponseEntity<ApiResponse<Void>> updateGroup(
            @PathVariable UUID id,
            @RequestBody Map<String, String> body,
            @RequestHeader(value = ProgramContext.HEADER, required = false) String programHeader) {
        String programId = programContext.requireActive(programHeader);
        groupService.requireGroup(id, programId, user(), true);
        groupService.update(id, body.get("name"), body.get("groupType"), body.get("description"));
        return ResponseEntity.ok(ApiResponse.message("Group updated"));
    }

    @PutMapping("/{id}/status")
    public ResponseEntity<ApiResponse<Void>> toggleStatus(
            @PathVariable UUID id,
            @RequestBody Map<String, Object> body,
            @RequestHeader(value = ProgramContext.HEADER, required = false) String programHeader) {
        String programId = programContext.requireActive(programHeader);
        Object v = body.get("isActive");
        boolean isActive = Boolean.TRUE.equals(v) || "true".equals(String.valueOf(v)) || "1".equals(String.valueOf(v));
        groupService.toggleStatus(id, isActive, user(), programId);
        return ResponseEntity.ok(ApiResponse.message(isActive ? "Group activated" : "Group deactivated"));
    }

    /** Owner (or sysadmin) can delete their own group. Members are cascade-deleted. */
    @DeleteMapping("/{id}")
    public ResponseEntity<ApiResponse<Void>> deleteGroup(
            @PathVariable UUID id,
            @RequestHeader(value = ProgramContext.HEADER, required = false) String programHeader) {
        String programId = programContext.requireActive(programHeader);
        groupService.requireGroup(id, programId, user(), true);
        groupService.delete(id, programId);
        return ResponseEntity.ok(ApiResponse.message("Group deleted"));
    }

    @PostMapping("/{id}/members")
    @RequirePermission("group.create")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> addMembers(
            @PathVariable UUID id,
            @Valid @RequestBody AddMembersRequest req,
            @RequestHeader(value = ProgramContext.HEADER, required = false) String programHeader) {
        String programId = programContext.requireActive(programHeader);
        groupService.requireGroup(id, programId, user(), true);
        List<Map<String, Object>> added = groupService.addMembers(id, req);
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.success(added, added.size() + " member(s) added"));
    }

    /** Owner (or sysadmin) can remove members of their own group. */
    @DeleteMapping("/members/{memberId}")
    public ResponseEntity<ApiResponse<Void>> removeMember(
            @PathVariable UUID memberId,
            @RequestHeader(value = ProgramContext.HEADER, required = false) String programHeader) {
        String programId = programContext.requireActive(programHeader);
        groupService.removeMember(memberId, programId, user());
        return ResponseEntity.ok(ApiResponse.message("Member removed"));
    }

    private AuthenticatedUser user() {
        return (AuthenticatedUser) SecurityContextHolder.getContext().getAuthentication().getPrincipal();
    }
}
