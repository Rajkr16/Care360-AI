# Phase 5 dashboards

The Patient, Doctor, and Admin dashboards are served from the existing static
pages and use the authenticated Spring Security session. `V2__create_dashboard_data.sql`
adds departments, doctor availability/account status, and appointments. Flyway
applies this migration before Hibernate validates the schema. Keep MySQL
credentials in environment variables as described in [authentication setup](./authentication.md).

## Role APIs

All mutation requests require the session CSRF token from `GET /api/auth/csrf`.

| Role | Endpoints |
| --- | --- |
| Patient | `GET /api/patient/dashboard`, `GET /api/patient/doctors`, `GET /api/patient/appointments/track?token={token}`, `POST /api/patient/appointments`, `PATCH /api/patient/appointments/{id}/cancel`, `PATCH /api/patient/appointments/{id}/reschedule`, `PUT /api/patient/profile` |
| Doctor | `GET /api/doctor/dashboard`, `POST /api/doctor/queue/next`, `POST /api/doctor/appointments/{id}/complete`, `PATCH /api/doctor/availability` |
| Admin | `GET /api/admin/dashboard`, `GET /api/admin/appointments`, `PATCH /api/admin/appointments/{id}/cancel`, `PATCH /api/admin/appointments/{id}/reschedule`, `PATCH /api/admin/doctors/{doctorId}/availability`, `POST /api/admin/departments`, `PATCH /api/admin/doctors/{doctorId}/departments/{departmentId}`, `GET/POST /api/admin/users`, `PATCH /api/admin/users/{userId}/status` |

The public homepage directory uses `GET /api/directory/doctors` (optional
`name` and `departmentId` filters) and `GET /api/directory/departments`.
Directory responses include only public doctor fields and are refreshed by the
homepage so active account or availability changes appear without a page reload.

Patient appointment operations verify ownership on the server. Doctor queue and
consultation operations are scoped to that doctor. Admin endpoints are restricted
to the ADMIN role. Passwords are never returned by dashboard/account responses.
The public homepage token tracker requires a signed-in patient and returns queue
details only when the token belongs to that patient; its response contains no
patient name, contact details, or appointment reason. The tracker refreshes its
status and queue position every 10 seconds.

## Data-backed metrics and pending work

Account totals, appointment totals, and queue entries are queried from MySQL.
Queue position is derived from booked and in-progress appointments for the
selected doctor and appointment date. Wait estimates use that doctor's actual
completed consultation durations from the preceding 30 days; no estimate is
shown until duration data exists. An active consultation already ahead in the
queue contributes only its estimated remaining time. The Admin average wait uses
the same recorded data across the active queue.

Admins can review and cancel booked appointments, change a doctor's availability,
assign doctors to departments, create doctor accounts, and enable or disable
doctor and patient accounts. Consultation availability is a current on/off
setting; time-based availability scheduling is not implemented.

Notification delivery is explicitly shown as pending because no delivery
provider or notification persistence has been added. Appointment reminders and
email/SMS/push delivery remain follow-on work.
