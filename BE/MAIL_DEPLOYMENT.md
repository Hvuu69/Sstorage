# Deploying OTP and account emails

The backend sends both password-reset OTP emails and temporary account credentials through Spring Mail. SMTP credentials belong on the backend host only; browser clients never send mail directly.

## Local setup

1. Copy `.env.example` to `.env` in the backend project directory.
2. Fill in the database, JWT and SMTP values. `.env` is ignored by Git; do not commit it.
3. For Gmail, enable 2-Step Verification and create an App Password. Use that App Password as `SMTP_PASSWORD`, not the normal Google account password.
4. Start the backend from its project directory so Spring can load `.env`.
5. Try **Quên mật khẩu** and account creation. Check backend logs for `Could not send password reset OTP email` or `WELCOME_EMAIL_FAILED` if a message does not arrive. Check spam and the sender provider's outbound-mail limits too.

The OTP request intentionally returns a generic response whether or not an account exists. If delivery fails, the backend logs a warning and removes the pending challenge; the browser therefore cannot distinguish a missing account from an SMTP outage. Account creation reports a delivery error and rolls back the new account if the welcome email cannot be sent.

## Run from another computer

For a shared system, deploy one backend to a server reachable by all clients. Configure `.env` (or equivalent server environment variables/secrets) on that backend with the SMTP and database values. Do not copy SMTP credentials into frontend environment files or source code. Allow outbound TCP traffic from the backend to the SMTP provider (typically port 587 with STARTTLS).

Build the frontend with `VITE_API_BASE_URL` set to the backend's reachable HTTPS URL. The default is `http://localhost:8081`, which makes each remote browser try to connect to its own computer. Each client's origin must also be listed, comma-separated, in backend `APP_CORS_ALLOWED_ORIGINS` (for example `https://app.example.com`). Rebuild the frontend after changing `VITE_API_BASE_URL`.

If each computer runs its own backend instead, every backend needs its own `.env` and SMTP network access. For production, prefer a central backend and keep secrets in the hosting provider's secret manager rather than a committed file.
