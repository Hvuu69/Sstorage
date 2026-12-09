
package com.backend.Sstorage.common.notification;

import com.backend.Sstorage.common.error.InvalidRequestException;
import com.backend.Sstorage.common.error.ResourceNotFoundException;
import com.backend.Sstorage.common.web.PageRequestFactory;
import com.backend.Sstorage.common.web.PageResponse;

import com.backend.Sstorage.security.user.AppUser;
import com.backend.Sstorage.security.user.UserRepository;

import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;

import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.sql.Timestamp;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

@Service
public class NotificationService {

    private static final Set<String> ALLOWED_SORTS =
            Set.of("createdAt");

    private static final Set<String> ALLOWED_TYPES =
            Set.of(
                    "WORKFLOW",
                    "STOCKTAKE",
                    "INVENTORY",
                    "REQUEST"
            );

    private static final RowMapper<NotificationResponse> ROW_MAPPER =
            (rs, rowNum) -> {

                Timestamp timestamp =
                        rs.getTimestamp("created_at");

                return new NotificationResponse(
                        rs.getObject("id", UUID.class),
                        rs.getString("title"),
                        rs.getString("message"),
                        rs.getString("notification_type"),
                        rs.getString("entity_type"),
                        rs.getObject("entity_id", UUID.class),
                        rs.getString("actor"),
                        timestamp == null
                                ? null
                                : timestamp.toInstant(),
                        rs.getBoolean("is_read")
                );
            };

    private final JdbcTemplate jdbcTemplate;

    private final UserRepository userRepository;

    public NotificationService(
            JdbcTemplate jdbcTemplate,
            UserRepository userRepository
    ) {

        this.jdbcTemplate = jdbcTemplate;
        this.userRepository = userRepository;
    }

    /**
     * Lấy danh sách thông báo theo:
     * - Loại nghiệp vụ.
     * - Trạng thái đã đọc/chưa đọc.
     * - Phân trang.
     */
    @Transactional(readOnly = true)
    public PageResponse<NotificationResponse> list(
            int page,
            int size,
            String sort,
            boolean unreadOnly,
            String rawType
    ) {

        UUID userId = currentUserId();

        String type = normalizeType(rawType);

        Pageable pageable = PageRequestFactory.create(
                page,
                size,
                sort,
                ALLOWED_SORTS
        );

        Sort.Order order =
                pageable.getSort().getOrderFor("createdAt");

        String direction =
                order != null && order.isAscending()
                        ? "ASC"
                        : "DESC";

        // Tổng số thông báo theo đúng hai bộ lọc.
        Long count = jdbcTemplate.queryForObject(
                """
                SELECT COUNT(*)

                FROM public.warehouse_notifications n

                LEFT JOIN public.warehouse_notification_reads r
                    ON r.notification_id = n.id
                    AND r.user_id = ?

                WHERE (? = FALSE OR r.notification_id IS NULL)

                  AND (
                      CAST(? AS VARCHAR) IS NULL
                      OR n.notification_type = ?
                  )
                """,

                Long.class,

                userId,
                unreadOnly,
                type,
                type
        );

        String sql = """
                SELECT
                    n.id,
                    n.title,
                    n.message,
                    n.notification_type,
                    n.entity_type,
                    n.entity_id,
                    n.actor,
                    n.created_at,
                    (r.notification_id IS NOT NULL) AS is_read

                FROM public.warehouse_notifications n

                LEFT JOIN public.warehouse_notification_reads r
                    ON r.notification_id = n.id
                    AND r.user_id = ?

                WHERE (? = FALSE OR r.notification_id IS NULL)

                  AND (
                      CAST(? AS VARCHAR) IS NULL
                      OR n.notification_type = ?
                  )

                ORDER BY n.created_at %s

                LIMIT ? OFFSET ?
                """.formatted(direction);

        List<NotificationResponse> content =
                jdbcTemplate.query(
                        sql,
                        ROW_MAPPER,
                        userId,
                        unreadOnly,
                        type,
                        type,
                        pageable.getPageSize(),
                        pageable.getOffset()
                );

        long total = count == null ? 0 : count;

        int totalPages =
                total == 0
                        ? 0
                        : (int) Math.ceil(
                        (double) total /
                                pageable.getPageSize()
                );

        return new PageResponse<>(
                content,
                pageable.getPageNumber(),
                pageable.getPageSize(),
                total,
                totalPages,
                List.of(
                        "createdAt," +
                                direction.toLowerCase(Locale.ROOT)
                )
        );
    }

    /**
     * Đếm thông báo chưa đọc theo loại nghiệp vụ.
     */
    @Transactional(readOnly = true)
    public long unreadCount(String rawType) {

        UUID userId = currentUserId();

        String type = normalizeType(rawType);

        Long count = jdbcTemplate.queryForObject(
                """
                SELECT COUNT(*)

                FROM public.warehouse_notifications n

                WHERE NOT EXISTS (
                    SELECT 1

                    FROM public.warehouse_notification_reads r

                    WHERE r.notification_id = n.id
                      AND r.user_id = ?
                )

                AND (
                    CAST(? AS VARCHAR) IS NULL
                    OR n.notification_type = ?
                )
                """,

                Long.class,

                userId,
                type,
                type
        );

        return count == null ? 0 : count;
    }

    /**
     * Đánh dấu một thông báo đã đọc.
     */
    @Transactional
    public void markRead(UUID notificationId) {

        UUID userId = currentUserId();

        Integer exists = jdbcTemplate.queryForObject(
                """
                SELECT COUNT(*)

                FROM public.warehouse_notifications

                WHERE id = ?
                """,

                Integer.class,
                notificationId
        );

        if (exists == null || exists == 0) {

            throw new ResourceNotFoundException(
                    "NOTIFICATION_NOT_FOUND",
                    "Không tìm thấy thông báo."
            );
        }

        jdbcTemplate.update(
                """
                INSERT INTO public.warehouse_notification_reads
                    (notification_id, user_id, read_at)

                VALUES (?, ?, NOW())

                ON CONFLICT (notification_id, user_id)
                DO NOTHING
                """,

                notificationId,
                userId
        );
    }

    /**
     * Đánh dấu tất cả thông báo đã đọc
     * đối với riêng người dùng hiện tại.
     */
    @Transactional
    public int markAllRead() {

        UUID userId = currentUserId();

        return jdbcTemplate.update(
                """
                INSERT INTO public.warehouse_notification_reads
                    (notification_id, user_id, read_at)

                SELECT
                    n.id,
                    ?,
                    NOW()

                FROM public.warehouse_notifications n

                ON CONFLICT (notification_id, user_id)
                DO NOTHING
                """,

                userId
        );
    }

    /**
     * Kiểm tra loại thông báo hợp lệ.
     */
    private String normalizeType(String rawType) {

        if (rawType == null || rawType.isBlank()) {
            return null;
        }

        String type = rawType.trim()
                .toUpperCase(Locale.ROOT);

        if (!ALLOWED_TYPES.contains(type)) {

            throw new InvalidRequestException(
                    "INVALID_NOTIFICATION_TYPE",
                    "Loại thông báo không hợp lệ."
            );
        }

        return type;
    }

    /**
     * Lấy ID người dùng từ phiên đăng nhập.
     */
    private UUID currentUserId() {

        Authentication authentication =
                SecurityContextHolder
                        .getContext()
                        .getAuthentication();

        if (authentication == null ||
                !authentication.isAuthenticated() ||
                "anonymousUser".equals(
                        authentication.getPrincipal()
                )) {

            throw new AccessDeniedException(
                    "Bạn cần đăng nhập để xem thông báo."
            );
        }

        Object principal =
                authentication.getPrincipal();

        if (principal instanceof AppUser appUser
                && appUser.getId() != null) {

            return appUser.getId();
        }

        return userRepository
                .findByEmailIgnoreCase(authentication.getName())
                .map(AppUser::getId)
                .orElseThrow(() ->
                        new InvalidRequestException(
                                "NOTIFICATION_USER_NOT_FOUND",
                                "Không xác định được tài khoản hiện tại."
                        )
                );
    }
}
