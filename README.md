# Bepi Guestbook

Lưu bút của [OnlyBepi](https://github.com/bachxuantrann/onlyBepi): chỉ người được mời vào được, đăng nhập bằng tài khoản OnlyBepi để đọc và để lại lời nhắn.

Đây là pet project đầu tiên **cắm vào hệ thống đăng nhập chung** của OnlyBepi (giai đoạn 2.5 trong roadmap của OnlyBepi). Mục đích chính là chứng minh mô hình tích hợp chạy được:

- Không có bảng `users`, không lưu mật khẩu. Tài khoản nằm ở Keycloak (realm `onlybepi`); lời nhắn gắn với người viết qua `owner_id` = claim `sub`.
- Đã đăng nhập ở Showcase hoặc Console của OnlyBepi thì mở Guestbook là đăng nhập luôn (SSO), không hỏi mật khẩu. Đăng xuất ở một app thì các app khác tự đăng xuất sau vài giây.
- Token của project khác (`aud` khác `guestbook-api`) không gọi được Guestbook API.

```
web/   React + Vite + TS — PKCE (oidc-client-ts + react-oidc-context), cổng 5174
api/   Spring Boot 4.1, Java 21 — OAuth2 resource server, Postgres + Flyway, cổng 8081
```

## Chạy ở máy

Cần môi trường dev của OnlyBepi đang chạy (Postgres có database `guestbook`, Keycloak có client `guestbook-web` và `guestbook-api`). Cả hai đã khai báo sẵn trong repo OnlyBepi (`infra/`).

```powershell
# API (trong api/)
./mvnw spring-boot:run "-Dspring-boot.run.profiles=dev"   # http://127.0.0.1:8081, profile dev có secret dev của guestbook-api
./mvnw verify              # test (cần Docker cho Testcontainers) + kiểm tra format
./mvnw spotless:apply      # format code
```

API tải danh sách chặn của OnlyBepi mỗi 10 giây (`GET /api/internal/revocations`, service account `guestbook-api`): token của người bị khoá, xoá hoặc "đăng xuất mọi thiết bị" bị 401, và khi nhận `user.deleted` thì xoá lời nhắn của người đó sau 1 phút. Trên VPS đặt `GUESTBOOK_API_CLIENT_SECRET` và `ONLYBEPI_API_URL`.

```powershell
# Web (trong web/), cần Node >= 24 và pnpm
pnpm install
pnpm dev                   # http://localhost:5174
pnpm check                 # kiểm tra kiểu
```

## API

| Endpoint | Ai gọi được | Ghi chú |
|---|---|---|
| `GET /api/messages?page=&size=` | Người được mời | Phân trang, mới nhất trước. `page` đếm từ 1, `size` 1–50 (mặc định 10). Trả `{ items, page, size, totalItems, totalPages }`. `mine`, `canDelete` tính theo người xem |
| `POST /api/messages` | Người được mời | `{ "content": "..." }`, 1–500 ký tự. Tên người viết lấy từ token |
| `DELETE /api/messages/{id}` | Người được mời và là chủ lời nhắn, client role `moderator` của `guestbook-api`, hoặc realm role `admin` | Không đủ quyền thì trả **404** như không tồn tại |
| `GET /api/me` | Mọi tài khoản đã đăng nhập | `sub`, tên, email, role |
| `GET /actuator/health` | Ai cũng được | |
| `/swagger-ui.html`, `/v3/api-docs` | Realm role `admin` | |

**Người được mời** là người có client role `member` của `guestbook-api`; realm role `admin` luôn vào được. Người chưa được mời đăng nhập được nhưng API trả 403 và web hiện màn hình "Bạn chưa được mời".

Lỗi trả về dạng `ProblemDetail`. Không token, sai chữ ký, hết hạn, sai `iss` hoặc `aud` → 401; thiếu role → 403.

## Keycloak

| Client | Kiểu | Ghi chú |
|---|---|---|
| `guestbook-web` | Public, PKCE S256 | Redirect `http://localhost:5174/*`, mapper Audience `guestbook-api` |
| `guestbook-api` | Confidential, chỉ service account | Audience của token, chứa client role `member`, `moderator`; service account có `revocation-read` trên `onlybepi-api` (dùng ở giai đoạn 3) |

Mời người, hoặc cho ai đó quyền kiểm duyệt (`moderator`): Console của OnlyBepi, trang project Guestbook, tab **Người dùng**. Có hiệu lực chậm nhất sau 5 phút.

## Biến môi trường

| Biến | Mặc định | |
|---|---|---|
| `DB_URL`, `DB_USERNAME`, `DB_PASSWORD` | `jdbc:postgresql://localhost:5432/guestbook`, `guestbook`, `guestbook` | API |
| `KEYCLOAK_ISSUER` | `http://localhost:8180/realms/onlybepi` | API |
| `CORS_ALLOWED_ORIGINS` | `http://localhost:5174` | API |
| `VITE_KEYCLOAK_URL`, `VITE_API_URL`, `VITE_SHOWCASE_URL` | xem `web/.env.example` | Web |

## Chưa làm (theo roadmap OnlyBepi)

- `RevokedSubjectFilter` và xoá lời nhắn khi người dùng xoá tài khoản (sự kiện `user.deleted`): giai đoạn 3.7.
- `onlybepi.yaml` và GitHub Action đẩy release lên OnlyBepi: giai đoạn 3.4.
- Cấu hình bảo mật đang copy từ OnlyBepi API; sau này gom vào Bepi SDK (giai đoạn 5).
