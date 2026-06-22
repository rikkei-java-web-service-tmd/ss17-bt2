# Phần 1 – Phân tích lỗi logic trong JwtAuthenticationFilter

## 1. Mô tả vấn đề

Sau khi triển khai `JwtAuthenticationFilter` và `SecurityConfig`, hệ thống vẫn trả về **403 Forbidden** dù client gửi JWT hợp lệ. Người dùng không được nhận diện trong `SecurityContextHolder`.

---

## 2. Phân tích điểm không nhất quán

### 2.1 Dòng lệnh gây lỗi

```java
if (StringUtils.hasText(jwt) && tokenProvider.validateToken(jwt, null)) {
    String username = tokenProvider.getUsernameFromJWT(jwt);
    UserDetails userDetails = userDetailsService.loadUserByUsername(username);
    // ⚠ Authentication KHÔNG bao giờ được thiết lập vào SecurityContextHolder
}
```

### 2.2 Hai lỗi chính

#### Lỗi 1 – Truyền `null` vào `validateToken`

Theo `JwtTokenProvider` chuẩn (Lesson 3), chữ ký phương thức là:

```java
public boolean validateToken(String token, UserDetails userDetails)
```

Bên trong, phương thức thực hiện kiểm tra **username khớp** và token **chưa hết hạn**:

```java
final String username = getUsernameFromJWT(token);
return (username.equals(userDetails.getUsername()) && !isTokenExpired(token));
//                          ↑ NullPointerException nếu userDetails == null
```

Khi truyền `null`, dòng `userDetails.getUsername()` ném **`NullPointerException`**, bị bắt bởi `catch (Exception ex)` bên ngoài và bị nuốt im lặng → điều kiện `if` không thỏa → không có xác thực nào được thiết lập.

**Hệ quả trực tiếp:** `SecurityContextHolder` rỗng → Spring Security coi request là **anonymous** → trả về 403.

#### Lỗi 2 – `UserDetails` được tải nhưng không được sử dụng

Ngay cả trong trường hợp `validateToken` không ném exception và trả về `false`, đoạn code sau đây:

```java
UserDetails userDetails = userDetailsService.loadUserByUsername(username);
```

…chỉ tải `UserDetails` mà **không tạo `UsernamePasswordAuthenticationToken`** và **không gọi `SecurityContextHolder.getContext().setAuthentication(...)`**.

Đây là bước cốt lõi để Spring Security nhận diện người dùng, nhưng hoàn toàn bị bỏ qua.

---

## 3. Luồng thực thi đúng so với thực tế

| Bước | Luồng đúng | Luồng lỗi (code gốc) |
|------|-----------|----------------------|
| 1 | Trích xuất JWT từ header | ✅ Đúng |
| 2 | Tải `UserDetails` từ username trong JWT | ❌ Tải SAU khi validate (sai thứ tự) |
| 3 | Gọi `validateToken(jwt, userDetails)` với đầy đủ tham số | ❌ Truyền `null` → NPE |
| 4 | Tạo `UsernamePasswordAuthenticationToken` | ❌ Hoàn toàn thiếu |
| 5 | Gọi `SecurityContextHolder.getContext().setAuthentication(auth)` | ❌ Hoàn toàn thiếu |

---

## 4. Sơ đồ so sánh

```
[Request]
    │
    ▼
getJwtFromRequest()
    │
    ├─[LỖI CODE GỐC]──────────────────────────────────────────────────┐
    │  validateToken(jwt, null)  ← NullPointerException → catch → bỏ │
    │  UserDetails được load nhưng không dùng để setAuthentication    │
    │  SecurityContextHolder trống → 403 Forbidden                    │
    └─────────────────────────────────────────────────────────────────┘
    │
    ├─[LUỒNG ĐÚNG]────────────────────────────────────────────────────┐
    │  getUsernameFromJWT(jwt)                                        │
    │  loadUserByUsername(username) → UserDetails                     │
    │  validateToken(jwt, userDetails) → true/false                   │
    │  new UsernamePasswordAuthenticationToken(userDetails, ...)      │
    │  SecurityContextHolder.getContext().setAuthentication(auth)      │
    │  → Request được xác thực → 200 OK                               │
    └─────────────────────────────────────────────────────────────────┘
```

---

## 5. Kết luận

Có **hai lỗi kết hợp** gây ra 403 Forbidden:

1. **`validateToken(jwt, null)`** — truyền `null` thay vì đối tượng `UserDetails` đã được tải, gây `NullPointerException` bị nuốt bởi `catch`.
2. **Thiếu `setAuthentication`** — dù `UserDetails` được tải, không có dòng nào tạo `UsernamePasswordAuthenticationToken` và đưa vào `SecurityContextHolder`, nên Spring Security không nhận diện người dùng.

**Phần 2** sẽ trình bày code đã sửa khắc phục cả hai điểm trên.
