# Authentication setup

The `mysql` Spring profile uses the existing `DB_URL`, `DB_USERNAME`, and
`DB_PASSWORD` settings. Keep the database credentials in the process environment;
the MySQL configuration file does not contain credential values. Flyway applies
`V1__create_users_table.sql` before Hibernate validates the schema.

## Create the first administrator

Public registration always creates a `PATIENT`. To create an initial
administrator, start the application once with both `mysql` and
`admin-bootstrap` profiles. The bootstrap does nothing if any `ADMIN` already
exists. The account email is fixed at `admin@care360.com`; `ADMIN_PASSWORD` is
the only required administrator environment variable. Optional `ADMIN_NAME`
and `ADMIN_MOBILE_NUMBER` values can customize the profile. The default mobile
number is a placeholder. Passwords are BCrypt-hashed before storage.

In PowerShell, enter the database and administrator values at prompts. The
password prompts are hidden, and the password is not placed in the command
history:

```powershell
$env:DB_URL = 'jdbc:mysql://localhost:3306/care360_db?serverTimezone=UTC'
$env:DB_USERNAME = Read-Host 'MySQL username'
$secureDbPassword = Read-Host 'MySQL password' -AsSecureString
$dbPasswordPointer = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secureDbPassword)
try {
    $env:DB_PASSWORD = [Runtime.InteropServices.Marshal]::PtrToStringBSTR($dbPasswordPointer)
}
finally {
    [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($dbPasswordPointer)
}

$secureAdminPassword = Read-Host 'Initial administrator password' -AsSecureString
$adminPasswordPointer = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secureAdminPassword)
try {
    $env:ADMIN_PASSWORD = [Runtime.InteropServices.Marshal]::PtrToStringBSTR($adminPasswordPointer)
}
finally {
    [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($adminPasswordPointer)
}

$env:ADMIN_NAME = 'Care360 Administrator'
$env:ADMIN_MOBILE_NUMBER = '+10000000000'
$env:SPRING_PROFILES_ACTIVE = 'mysql,admin-bootstrap'
$env:SERVER_PORT = '8082'
.\mvnw.cmd spring-boot:run
```

Run the bootstrap on another port (8082 here) if the normal application is
already running on 8081. After the log reports that an initial administrator
was created, stop the temporary instance with Ctrl+C. The existing app on 8081
will see the new account through MySQL without a database reset.

```powershell
Remove-Item Env:ADMIN_PASSWORD, Env:ADMIN_NAME, Env:ADMIN_MOBILE_NUMBER,
    Env:SERVER_PORT -ErrorAction SilentlyContinue
$env:SPRING_PROFILES_ACTIVE = 'mysql,local'
```

Do not routinely run with `admin-bootstrap` enabled. If an administrator
already exists, bootstrap skips creation and does not change any account.
Authenticated administrators can create doctor or additional administrator
accounts at `POST /api/admin/users`.

The admin portal is available at `/admin/` on the application port; it redirects
authenticated administrators to the protected `admin-dashboard.html`. Admin
login uses the same `login.html` form and role-based login response as other
accounts.

## Run and verify with MySQL

The `local` profile makes only `GET /api/health/database` public. Use
`mysql,local` for local development; use `mysql` alone in deployed environments.

Stop any existing Care360 server first (for example, press Ctrl+C in its
terminal). In the same PowerShell process, make sure `DB_USERNAME` and
`DB_PASSWORD` are set; enter the password with `Read-Host -AsSecureString`
rather than typing it directly into a command. Then start the MySQL profile:

```powershell
$env:SPRING_PROFILES_ACTIVE = 'mysql,local'
.\mvnw.cmd spring-boot:run
```

In another PowerShell window, check the sanitized database health response:

```powershell
Invoke-RestMethod -Uri 'http://localhost:8080/api/health/database'
```

The expected response reports `UP` and `available` only. Then register a
fictional patient using `register.html` and log in with that account; successful
registration followed by login verifies the account can be persisted and loaded.

## Authentication endpoints

- `GET /api/auth/csrf` provides the CSRF token for same-origin requests.
- `POST /api/auth/register` creates patient accounts and rejects duplicate email.
- `POST /api/auth/login` accepts form-encoded `email` and `password`, then returns
  the role-specific dashboard URL and establishes a server-side session.
- `GET /api/auth/me` returns the authenticated user's safe profile.
- `POST /api/auth/logout` invalidates the session and requires a CSRF token.
- `GET /api/admin/users` and `POST /api/admin/users` require the `ADMIN` role.
- `GET /api/admin/appointments` and admin appointment/doctor availability
  updates require the `ADMIN` role and CSRF protection for mutations.

For production HTTPS, set `SESSION_COOKIE_SECURE=true` in the application
environment.
