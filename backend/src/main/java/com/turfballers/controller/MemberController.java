package com.turfballers.controller;

import com.turfballers.dto.Requests;
import com.turfballers.dto.Responses.*;
import com.turfballers.entity.Enums.MemberStatus;
import com.turfballers.service.MemberService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/members")
public class MemberController {
    private final MemberService members;

    MemberController(MemberService members) {
        this.members = members;
    }

    @GetMapping
    PageResult<MemberView> search(@RequestParam(required = false) String search,
                                  @RequestParam(required = false) MemberStatus status,
                                  @RequestParam(defaultValue = "0") int page,
                                  @RequestParam(defaultValue = "10") int size) {
        return members.search(search, status, page, size);
    }

    @GetMapping("/{id}")
    MemberDetail detail(@PathVariable Long id) {
        return members.detail(id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    MemberView create(@Valid @RequestBody Requests.MemberForm body) {
        return members.create(body);
    }

    @PutMapping("/{id}")
    MemberView update(@PathVariable Long id, @Valid @RequestBody Requests.MemberForm body) {
        return members.update(id, body);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void deactivate(@PathVariable Long id) {
        members.deactivate(id);
    }
}
