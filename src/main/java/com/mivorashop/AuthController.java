
package com.mivorashop;

import java.time.LocalDateTime;
import java.util.Map;
import java.util.Locale;
import com.mivorashop.entity.PasswordResetToken;
import com.mivorashop.repository.PasswordResetTokenRepository;
import com.mivorashop.repository.SellerProfileRepository;
import com.mivorashop.service.AuditService;
import com.mivorashop.service.NotificationService;
import com.mivorashop.service.SecurityTokenService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/auth")
class AuthController {

    private final UserRepository users;
    private final SellerProfileRepository sellerProfiles;
    private final PasswordResetTokenRepository resetTokens;
    private final PasswordEncoder encoder;
    private final SecurityTokenService tokenService;
    private final AuditService auditService;
    private final NotificationService notificationService;
    private final boolean exposeDevResetToken;

    AuthController(
            UserRepository users,
            SellerProfileRepository sellerProfiles,
            PasswordResetTokenRepository resetTokens,
            PasswordEncoder encoder,
            SecurityTokenService tokenService,
            AuditService auditService,
            NotificationService notificationService,
            @Value("${app.auth.expose-dev-reset-token:false}") boolean exposeDevResetToken) {
        this.users = users;
        this.sellerProfiles = sellerProfiles;
        this.resetTokens = resetTokens;
        this.encoder = encoder;
        this.tokenService = tokenService;
        this.auditService = auditService;
        this.notificationService = notificationService;
        this.exposeDevResetToken = exposeDevResetToken;
    }

    record RegisterRequest(
        @NotBlank @Size(max = 100) String fullName,
        @NotBlank @Email @Size(max = 150) String email,
        @Size(max = 20) String phone,
        @Size(max = 500) String deliveryAddress,
        @NotBlank @Size(min = 8, max = 72) String password,
        @NotBlank String role,

        @Size(max = 150) String businessName,
        @Size(max = 150) String shopName,
        @Size(max = 500) String shopAddress,
        @Size(max = 2000) String businessDetails,
        @Size(max = 1000) String businessDocument,
        @Size(max = 100) String city,
        @Size(max = 100) String state,
        @Size(max = 20) String postalCode
    ) {}

    record LoginRequest(
        @NotBlank @Email String email,
        @NotBlank String password
    ) {}

    record ProfileRequest(
        @NotBlank @Size(max = 100) String fullName,
        @Size(max = 20) String phone,
        @Size(max = 500) String deliveryAddress,
        @Size(max = 100) String city,
        @Size(max = 100) String state,
        @Size(max = 20) String postalCode
    ) {}

    record ForgotPasswordRequest(@NotBlank @Email String email) {}

    record ResetPasswordRequest(
        @NotBlank String token,
        @NotBlank @Size(min = 8, max = 72) String newPassword
    ) {}

    record ChangePasswordRequest(
        @NotBlank String currentPassword,
        @NotBlank @Size(min = 8, max = 72) String newPassword
    ) {}

    record UserView(
        Long id,
        String fullName,
        String email,
        String role,
        String status,
        String phone,
        String deliveryAddress,
        String city,
        String state,
        String postalCode,
        String shopName,
        String businessName
    ) {}

    private UserView view(AppUser u) {
        return new UserView(
            u.id, u.fullName, u.email, u.role, u.status,
            u.phone, u.deliveryAddress, u.city, u.state, u.postalCode,
            u.shopName, u.businessName
        );
    }

    @PostMapping("/register")
    @ResponseStatus(HttpStatus.CREATED)
    @Transactional
    UserView register(@Valid @RequestBody RegisterRequest r, HttpServletRequest request) {
        if (!"CUSTOMER".equals(r.role().trim().toUpperCase(Locale.ROOT))) {
            throw new ResponseStatusException(
                HttpStatus.BAD_REQUEST,
                "This registration form only creates customer accounts; use the seller application for seller accounts"
            );
        }

        return createAccount(r, "CUSTOMER", request);
    }

    @PostMapping("/seller/register")
    @ResponseStatus(HttpStatus.CREATED)
    @Transactional
    UserView registerSeller(@Valid @RequestBody RegisterRequest r, HttpServletRequest request) {
        return createAccount(r, "SELLER", request);
    }

    private UserView createAccount(RegisterRequest r, String role, HttpServletRequest request) {

        String email = r.email().trim().toLowerCase(Locale.ROOT);
        if (users.existsByEmail(email)) {
            throw new ResponseStatusException(
                HttpStatus.CONFLICT,
                "Email is already registered"
            );
        }

        // Seller business details validation
        if (role.equals("SELLER")) {
            if (r.shopName() == null || r.shopName().isBlank()
                || r.shopAddress() == null || r.shopAddress().isBlank()
                || r.businessDetails() == null || r.businessDetails().isBlank()) {

                throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Shop name, address and business details are required"
                );
            }
        }

        AppUser u = new AppUser(
            r.fullName().trim(),
            email,
            r.phone(),
            encoder.encode(r.password()),
            role
        );
        u.deliveryAddress = r.deliveryAddress();
        u.city = r.city();
        u.state = r.state();
        u.postalCode = r.postalCode();

        if (role.equals("SELLER")) {
            u.shopName = r.shopName().trim();
            u.businessName = (r.businessName() == null || r.businessName().isBlank())
                    ? r.shopName().trim() : r.businessName().trim();
            u.shopAddress = r.shopAddress().trim();
            u.businessDetails = r.businessDetails().trim();
            u.businessDocument = r.businessDocument();
        }

        u = users.save(u);

        if (role.equals("SELLER")) {
            SellerProfile profile = new SellerProfile();
            profile.userId = u.id;
            profile.mobileNumber = u.phone;
            profile.shopName = u.shopName;
            profile.businessName = u.businessName;
            profile.shopAddress = u.shopAddress;
            profile.businessDetails = u.businessDetails;
            profile.businessDocument = u.businessDocument;
            profile.city = u.city;
            profile.state = u.state;
            profile.postalCode = u.postalCode;
            profile.approvalStatus = "PENDING";
            sellerProfiles.save(profile);
        }

        auditService.log(u, "REGISTER_" + role, "USER", u.id, "Account created for " + u.email, request);
        notificationService.notifyUser(u.id, "WELCOME",
                "Welcome to MivoraShop!",
                "SELLER".equals(role)
                        ? "Your seller application has been submitted and is awaiting admin approval."
                        : "Your customer account is active. Happy shopping!",
                "SELLER".equals(role) ? "/seller.html" : "/customer.html");

        return view(u);
    }

    @PostMapping("/login")
    UserView login(
        @Valid @RequestBody LoginRequest r,
        HttpServletRequest request,
        HttpServletResponse response,
        HttpSession session
    ) {
        AppUser u = users.findByEmail(r.email().trim().toLowerCase(Locale.ROOT))
            .orElseThrow(() -> new ResponseStatusException(
                HttpStatus.UNAUTHORIZED,
                "Invalid email or password"
            ));

        if (!encoder.matches(r.password(), u.passwordHash)
            || (!"ACTIVE".equals(u.status)
            && !"APPROVED".equals(u.status))) {

            auditService.log(u, "LOGIN_FAILED", "USER", u.id, "Failed login attempt", request);
            throw new ResponseStatusException(
                HttpStatus.UNAUTHORIZED,
                "Invalid credentials or account not approved"
            );
        }

        u.lastLoginAt = LocalDateTime.now();
        users.save(u);

        request.changeSessionId();
        session.setAttribute("userId", u.id);
        response.setHeader("X-Auth-Token", tokenService.issueJwt(u.id, u.role));
        auditService.log(u, "LOGIN_SUCCESS", "USER", u.id, "Signed in successfully", request);
        return view(u);
    }

    @PostMapping("/logout")
    Map<String, String> logout(HttpSession session, HttpServletRequest request) {
        AppUser u = ApiSupport.optionalCurrent(session, users);
        if (u != null) {
            auditService.log(u, "LOGOUT", "USER", u.id, "Signed out", request);
        }
        session.invalidate();
        return Map.of("message", "Logged out successfully");
    }

    @PostMapping("/forgot-password")
    @Transactional
    Map<String, String> forgotPassword(@Valid @RequestBody ForgotPasswordRequest r, HttpServletRequest request) {
        String email = r.email().trim().toLowerCase(Locale.ROOT);
        var userOpt = users.findByEmail(email);
        if (userOpt.isEmpty()) {
            // Do not reveal account existence
            return Map.of("message", "If an account exists with this email, a password reset link has been generated.");
        }
        AppUser user = userOpt.get();
        String rawToken = tokenService.generateOpaqueToken();
        String hash = tokenService.sha256(rawToken);
        resetTokens.save(new PasswordResetToken(user.id, hash, LocalDateTime.now().plusMinutes(30)));
        auditService.log(user, "PASSWORD_RESET_REQUESTED", "USER", user.id, "Reset token created", request);
        notificationService.notifyUser(user.id, "SECURITY",
                "Password reset requested",
                "A password reset token was generated for your account (valid for 30 minutes).",
                "/forgot-password.html");
        if (exposeDevResetToken) {
            return Map.of(
                    "message", "Password reset token generated.",
                    "resetToken", rawToken);
        }
        return Map.of("message", "If an account exists with this email, a password reset link has been generated.");
    }

    @PostMapping("/reset-password")
    @Transactional
    Map<String, String> resetPassword(@Valid @RequestBody ResetPasswordRequest r, HttpServletRequest request) {
        String hash = tokenService.sha256(r.token().trim());
        PasswordResetToken prt = resetTokens.findByTokenHash(hash)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid or expired reset token"));
        if (Boolean.TRUE.equals(prt.used) || prt.expiresAt.isBefore(LocalDateTime.now())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid or expired reset token");
        }
        AppUser user = users.findById(prt.userId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Account not found"));
        user.passwordHash = encoder.encode(r.newPassword());
        users.save(user);
        prt.used = true;
        resetTokens.save(prt);
        auditService.log(user, "PASSWORD_RESET_COMPLETED", "USER", user.id, "Password reset completed", request);
        return Map.of("message", "Password updated successfully. You can now sign in.");
    }

    @PutMapping("/change-password")
    @Transactional
    Map<String, String> changePassword(
            @Valid @RequestBody ChangePasswordRequest r,
            HttpSession session,
            HttpServletRequest request) {
        AppUser user = ApiSupport.current(session, users);
        if (!encoder.matches(r.currentPassword(), user.passwordHash)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Current password is incorrect");
        }
        user.passwordHash = encoder.encode(r.newPassword());
        users.save(user);
        auditService.log(user, "PASSWORD_CHANGED", "USER", user.id, "Password changed by user", request);
        return Map.of("message", "Password changed successfully");
    }

    @GetMapping("/me")
    UserView me(HttpSession session) {
        return view(ApiSupport.current(session, users));
    }

    @PutMapping("/profile")
    UserView updateProfile(
        @Valid @RequestBody ProfileRequest request,
        HttpSession session,
        HttpServletRequest httpRequest
    ) {
        AppUser user = ApiSupport.current(session, users);
        user.fullName = request.fullName().trim();
        user.phone = request.phone() == null ? null : request.phone().trim();
        user.deliveryAddress = request.deliveryAddress() == null
                ? null : request.deliveryAddress().trim();
        if (request.city() != null) user.city = request.city().trim();
        if (request.state() != null) user.state = request.state().trim();
        if (request.postalCode() != null) user.postalCode = request.postalCode().trim();
        user = users.save(user);
        auditService.log(user, "PROFILE_UPDATED", "USER", user.id, "Profile details updated", httpRequest);
        return view(user);
    }
}
