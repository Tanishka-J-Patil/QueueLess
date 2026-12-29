# Test Cases

| ID | Area | Scenario | Expected | Actual | Status |
|---|---|---|---|---|---|
| TC-01 | Auth | Register patient (with `role: ADMIN` ignored) | 201, `PATIENT`, BCrypt hash | 201, hashed `PATIENT` | PASS |
| TC-02 | Auth | Duplicate email registration | 409 `EMAIL_ALREADY_EXISTS` | 409 | PASS |
| TC-03 | Auth | All 4 roles login + `/api/auth/me` | 200 with matching role | 200 | PASS |
| TC-04 | Auth | Wrong password / unauthenticated / deactivated user | 401 | 401 | PASS |
| TC-05 | Auth | Role RBAC (`PATIENT`, `RECEPTIONIST`, `DOCTOR` vs admin routes) | 403 | 403 | PASS |
| TC-06 | Appt | Status transitions (all 49 pairs) | Allowed pass, invalid throw 409 | 49/49 matched | PASS |
| TC-07 | Appt | Book past date / unavailable day / inactive doctor | 400 / 409 / 409 | 400 / 409 / 409 | PASS |
| TC-08 | Appt | Double booking & patient overlap | 409 `SLOT_TAKEN` / `PATIENT_OVERLAP` | 409 | PASS |
| TC-09 | Appt | Cancel then rebook same slot (MySQL `active_marker`) | 200 then 201 | 200 then 201 | PASS |
| TC-10 | Appt | Other patient view/cancel/reschedule; other doctor availability | 403 | 403 | PASS |
| TC-11 | Queue | Walk-in, online slot ordering, reorder preservation, non-reused tokens | `Q001`..`Q005`, order preserved | Matched | PASS |
| TC-12 | Queue | Duplicate check-in, double call-next, non-first start, wrong doctor, early no-show | 409 / 403 | Matched | PASS |
| TC-13 | Wait | 0/1/many ahead, `<5` fallback, serving overrun (min 2), unavailable/inactive/cancelled | Exact formula / null estimate | Matched | PASS |
| TC-14 | E2E | Register → login → book → check-in → token → start → complete → status → admin report | Full flow passes | Passed | PASS |
| TC-15 | Conc | 8 patients book 1 slot (20 trials) | 1 success, 7 conflicts each trial | 20/20 passed | PASS |
| TC-16 | Conc | 2 simultaneous call-next (20 trials) | 1 success, 1 conflict each trial | 20/20 passed | PASS |
| TC-17 | Conc | 20 simultaneous check-ins | 20 unique contiguous `Q001`–`Q020`, 0 errors | Passed | PASS |
