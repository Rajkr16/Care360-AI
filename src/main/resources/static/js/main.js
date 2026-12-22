(() => {
  const root = document.documentElement;
  const themeKey = 'care360-theme';

  try {
    const savedTheme = localStorage.getItem(themeKey);
    if (savedTheme === 'light' || savedTheme === 'dark') {
      root.dataset.theme = savedTheme;
    }
  } catch {
    // Theme persistence is optional when storage is unavailable.
  }

  document.querySelectorAll('[data-theme-toggle]').forEach((button) => {
    const updateLabel = () => {
      const isDark = root.dataset.theme === 'dark';
      button.setAttribute('aria-label', isDark ? 'Switch to light mode' : 'Switch to dark mode');
    };

    updateLabel();
    button.addEventListener('click', () => {
      const nextTheme = root.dataset.theme === 'dark' ? 'light' : 'dark';
      root.dataset.theme = nextTheme;
      updateLabel();
      try {
        localStorage.setItem(themeKey, nextTheme);
      } catch {
        // Keep the selected theme for this page even if storage is unavailable.
      }
    });
  });

  const menuToggle = document.querySelector('.menu-toggle');
  const navigation = document.querySelector('#primary-nav');
  if (menuToggle && navigation) {
    const closeMenu = () => {
      menuToggle.setAttribute('aria-expanded', 'false');
      menuToggle.setAttribute('aria-label', 'Open navigation');
      navigation.classList.remove('is-open');
    };

    menuToggle.addEventListener('click', () => {
      const isOpen = menuToggle.getAttribute('aria-expanded') === 'true';
      menuToggle.setAttribute('aria-expanded', String(!isOpen));
      menuToggle.setAttribute('aria-label', isOpen ? 'Open navigation' : 'Close navigation');
      navigation.classList.toggle('is-open', !isOpen);
    });
    navigation.querySelectorAll('a').forEach((link) => link.addEventListener('click', closeMenu));
    document.addEventListener('keydown', (event) => {
      if (event.key === 'Escape') closeMenu();
    });
  }

  const tokenForm = document.querySelector('#token-form');
  const tokenInput = document.querySelector('#token-input');
  const tokenFeedback = document.querySelector('#token-feedback');
  const queueDetails = document.querySelector('[data-queue-details]');
  const queueEmpty = document.querySelector('[data-queue-empty]');
  let queueRefreshTimer = null;
  let queueRequestId = 0;
  let queueRefreshFailed = false;

  const queueStatusLabels = {
    BOOKED: 'Booked · waiting',
    IN_PROGRESS: 'In consultation',
    COMPLETED: 'Completed',
    CANCELLED: 'Cancelled'
  };

  const isActiveQueueStatus = (status) => status === 'BOOKED' || status === 'IN_PROGRESS';

  const clearQueueRefresh = () => {
    if (queueRefreshTimer !== null) {
      window.clearInterval(queueRefreshTimer);
      queueRefreshTimer = null;
    }
  };

  const renderQueue = (appointment) => {
    const active = isActiveQueueStatus(appointment.status);
    const doctorLine = `${appointment.doctorName} · ${appointment.departmentName}`;
    document.querySelector('[data-queue-doctor]').textContent = doctorLine;
    document.querySelector('[data-queue-status]').textContent =
      queueStatusLabels[appointment.status] || appointment.status;
    document.querySelector('[data-queue-token]').textContent = appointment.token;
    document.querySelector('[data-queue-time]').textContent =
      `Appointment: ${new Intl.DateTimeFormat(undefined, {
        dateStyle: 'medium',
        timeStyle: 'short'
      }).format(new Date(appointment.scheduledAt))}`;
    document.querySelector('[data-queue-position]').textContent = active
      ? `#${appointment.queuePosition}`
      : 'Not in queue';
    document.querySelector('[data-queue-ahead]').textContent = active
      ? String(appointment.patientsAhead)
      : '—';
    document.querySelector('[data-queue-wait]').textContent = active
      ? appointment.estimatedWaitMinutes === null
        ? 'Unavailable'
        : `${appointment.estimatedWaitMinutes} min`
      : 'Not in queue';
    document.querySelector('[data-queue-estimate]').textContent = active
      ? appointment.estimatedWaitMinutes === null
        ? 'A wait estimate is unavailable because there is not enough recent consultation history.'
        : 'Estimated wait uses this doctor’s recent completed consultation durations. It is an estimate, not a guarantee.'
      : 'This appointment is no longer waiting in the queue.';
    queueEmpty.hidden = true;
    queueDetails.hidden = false;
  };

  const requestQueueUpdate = async (token, requestId, automatic) => {
    try {
      const response = await fetch(
        `/api/patient/appointments/track?token=${encodeURIComponent(token)}`,
        { credentials: 'same-origin', cache: 'no-store' }
      );
      if (requestId !== queueRequestId) return;

      if (response.status === 401 || response.status === 403) {
        clearQueueRefresh();
        queueDetails.hidden = true;
        queueEmpty.hidden = false;
        queueEmpty.textContent = 'Please log in to the patient account that booked this appointment to view its queue.';
        tokenFeedback.textContent = queueEmpty.textContent;
        tokenFeedback.classList.remove('is-success');
        tokenFeedback.classList.add('is-error');
        return;
      }

      const appointment = await readApiResponse(response);
      if (requestId !== queueRequestId) return;
      renderQueue(appointment);
      const active = isActiveQueueStatus(appointment.status);
      if (!automatic) {
        tokenFeedback.textContent = active
          ? 'Appointment loaded. Queue details refresh automatically every 10 seconds.'
          : `Appointment status: ${queueStatusLabels[appointment.status] || appointment.status}.`;
        tokenFeedback.classList.remove('is-error');
        tokenFeedback.classList.add('is-success');
        queueRefreshFailed = false;
        if (active) {
          queueRefreshTimer = window.setInterval(
            () => requestQueueUpdate(token, requestId, true),
            10000
          );
        }
      } else if (!active) {
        clearQueueRefresh();
        tokenFeedback.textContent =
          `Appointment status: ${queueStatusLabels[appointment.status] || appointment.status}.`;
        tokenFeedback.classList.remove('is-error');
        tokenFeedback.classList.add('is-success');
      } else if (queueRefreshFailed) {
        tokenFeedback.textContent = 'Queue information is live again.';
        tokenFeedback.classList.remove('is-error');
        tokenFeedback.classList.add('is-success');
        queueRefreshFailed = false;
      }
    } catch (error) {
      if (requestId !== queueRequestId) return;
      const message = error instanceof Error
        ? error.message
        : 'Unable to load appointment details. Please try again.';
      if (!automatic) {
        queueDetails.hidden = true;
        queueEmpty.hidden = false;
        queueEmpty.textContent = message;
        tokenFeedback.textContent = message;
      } else {
        tokenFeedback.textContent = 'Unable to refresh queue information. We’ll try again in 10 seconds.';
        queueRefreshFailed = true;
      }
      tokenFeedback.classList.remove('is-success');
      tokenFeedback.classList.add('is-error');
    }
  };

  tokenForm?.addEventListener('submit', (event) => {
    event.preventDefault();
    const token = tokenInput.value.trim().toUpperCase();
    if (!token) return;

    queueRequestId += 1;
    clearQueueRefresh();
    queueDetails.hidden = true;
    queueEmpty.hidden = false;
    queueEmpty.textContent = 'Loading your appointment queue…';
    queueRefreshFailed = false;
    tokenFeedback.textContent = '';
    tokenFeedback.classList.remove('is-success', 'is-error');
    requestQueueUpdate(token, queueRequestId, false);
  });

  window.addEventListener('beforeunload', clearQueueRefresh);

  const requestCsrfToken = async () => {
    const response = await fetch('/api/auth/csrf', { credentials: 'same-origin' });
    if (!response.ok) {
      throw new Error('Unable to start a secure request. Reload the page and try again.');
    }

    const payload = await response.json();
    if (!payload.token) {
      throw new Error('Unable to start a secure request. Reload the page and try again.');
    }
    return payload.token;
  };

  const readApiResponse = async (response) => {
    if (!response.headers.get('content-type')?.includes('application/json')) {
      throw new Error('The server returned an unexpected response. Please try again.');
    }

    const payload = await response.json();
    if (!response.ok) {
      throw new Error(payload.message || 'The request could not be completed.');
    }
    return payload;
  };

  const doctorSearchInput = document.querySelector('#doctor-search-input');
  const doctorDepartmentFilter = document.querySelector('#doctor-department-filter');
  const doctorResults = document.querySelector('#doctor-results');
  const doctorEmptyState = document.querySelector('#doctor-empty-state');
  const departmentResults = document.querySelector('[data-department-results]');
  const departmentEmptyState = document.querySelector('[data-department-empty]');

  if (doctorSearchInput && doctorDepartmentFilter && doctorResults && doctorEmptyState) {
    let doctorRequestSequence = 0;
    let departmentRequestSequence = 0;
    let doctorSearchTimer = null;
    let doctorRefreshTimer = null;
    let departmentsLoaded = false;

    const doctorNameWithoutPrefixes = (name) =>
      name.replace(/^(?:(?:dr\.\s*)|(?:dr\s+))+/i, '').trim();
    const displayDoctorName = (name) => `Dr. ${doctorNameWithoutPrefixes(name)}`;

    const renderDoctors = (doctors) => {
      doctorResults.replaceChildren();
      if (!doctors.length) {
        doctorEmptyState.textContent = doctorSearchInput.value.trim()
          || doctorDepartmentFilter.value
          ? 'No doctors found for that name or department. Try changing your search.'
          : 'No active doctors are available right now. Please check back soon.';
        doctorEmptyState.hidden = false;
        return;
      }

      doctorEmptyState.hidden = true;
      const avatarThemes = ['avatar-teal', 'avatar-blue', 'avatar-lilac', 'avatar-peach'];
      doctors.forEach((doctor, index) => {
        const cleanName = doctorNameWithoutPrefixes(doctor.fullName);
        const card = document.createElement('article');
        card.className = 'doctor-tile';

        const avatar = document.createElement('div');
        avatar.className = `doctor-avatar ${avatarThemes[index % avatarThemes.length]}`;
        avatar.textContent = cleanName.split(/\s+/).filter(Boolean).slice(0, 2)
          .map((part) => part[0].toUpperCase()).join('') || 'DR';

        const details = document.createElement('div');
        details.className = 'doctor-info';
        const department = document.createElement('span');
        department.className = 'doctor-department';
        department.textContent = doctor.department;
        const heading = document.createElement('h3');
        heading.textContent = displayDoctorName(doctor.fullName);
        const availability = document.createElement('p');
        availability.className = doctor.available ? 'status-available' : 'status-unavailable';
        availability.textContent = doctor.available
          ? 'Accepting appointments'
          : 'Currently unavailable';
        details.append(department, heading, availability);

        const bookButton = document.createElement('button');
        bookButton.type = 'button';
        bookButton.className = 'button button-primary button-small doctor-book-button';
        bookButton.textContent = 'Book appointment';
        bookButton.disabled = !doctor.available;
        bookButton.setAttribute('aria-label', `Book an appointment with ${displayDoctorName(doctor.fullName)}`);
        bookButton.addEventListener('click', () => {
          const query = new URLSearchParams({
            doctorId: String(doctor.id),
            next: 'appointment'
          });
          window.location.assign(`/login.html?${query.toString()}`);
        });

        card.append(avatar, details, bookButton);
        doctorResults.append(card);
      });
    };

    const refreshDoctors = async () => {
      const requestSequence = ++doctorRequestSequence;
      const query = new URLSearchParams();
      const name = doctorSearchInput.value.trim();
      const departmentId = doctorDepartmentFilter.value;
      if (name) query.set('name', name);
      if (departmentId) query.set('departmentId', departmentId);

      doctorResults.setAttribute('aria-busy', 'true');
      try {
        const response = await fetch(`/api/directory/doctors?${query.toString()}`, {
          credentials: 'same-origin',
          cache: 'no-store'
        });
        const doctors = await readApiResponse(response);
        if (requestSequence !== doctorRequestSequence) return;
        renderDoctors(doctors);
      } catch {
        if (requestSequence !== doctorRequestSequence) return;
        doctorResults.replaceChildren();
        doctorEmptyState.textContent =
          'Doctor listings are temporarily unavailable. Please try again shortly.';
        doctorEmptyState.hidden = false;
      } finally {
        if (requestSequence === doctorRequestSequence) {
          doctorResults.removeAttribute('aria-busy');
        }
      }
    };

    const renderDepartments = (departments) => {
      const selectedDepartment = doctorDepartmentFilter.value;
      doctorDepartmentFilter.replaceChildren(new Option('All departments', ''));
      departments.forEach((department) => {
        doctorDepartmentFilter.add(new Option(department.name, String(department.id)));
      });
      if (departments.some((department) => String(department.id) === selectedDepartment)) {
        doctorDepartmentFilter.value = selectedDepartment;
      }
      if (departmentResults) {
        departmentResults.replaceChildren();
        departments.forEach((department) => {
          const card = document.createElement('a');
          card.className = 'department-card';
          card.href = '#find-doctor';
          card.dataset.departmentId = String(department.id);
          const icon = document.createElement('span');
          icon.className = 'department-icon icon-generic';
          icon.setAttribute('aria-hidden', 'true');
          icon.textContent = '+';
          const name = document.createElement('strong');
          name.textContent = department.name;
          const description = document.createElement('small');
          description.textContent = 'Explore this department';
          const arrow = document.createElement('span');
          arrow.className = 'department-link-arrow';
          arrow.setAttribute('aria-hidden', 'true');
          arrow.textContent = '↗';
          card.append(icon, name, description, arrow);
          card.addEventListener('click', () => {
            doctorDepartmentFilter.value = String(department.id);
            doctorDepartmentFilter.dispatchEvent(new Event('change', { bubbles: true }));
          });
          departmentResults.append(card);
        });
      }

      if (departmentEmptyState) {
        departmentEmptyState.hidden = departments.length > 0;
        departmentEmptyState.textContent = departments.length
          ? ''
          : 'No departments are currently listed.';
      }
      departmentsLoaded = true;
    };

    const refreshDepartments = async () => {
      const requestSequence = ++departmentRequestSequence;
      try {
        const response = await fetch('/api/directory/departments', {
          credentials: 'same-origin',
          cache: 'no-store'
        });
        const departments = await readApiResponse(response);
        if (requestSequence !== departmentRequestSequence) return;
        const selectedDepartment = doctorDepartmentFilter.value;
        renderDepartments(departments);
        if (selectedDepartment && !departments.some(
          (department) => String(department.id) === selectedDepartment
        )) {
          refreshDoctors();
        }
      } catch {
        if (requestSequence !== departmentRequestSequence || departmentsLoaded) return;
        if (departmentEmptyState) {
          departmentEmptyState.textContent =
            'Departments are temporarily unavailable. Please try again shortly.';
          departmentEmptyState.hidden = false;
        }
      }
    };

    const scheduleDoctorRefresh = () => {
      window.clearTimeout(doctorSearchTimer);
      doctorSearchTimer = window.setTimeout(refreshDoctors, 180);
    };
    doctorSearchInput.addEventListener('input', scheduleDoctorRefresh);
    doctorDepartmentFilter.addEventListener('change', scheduleDoctorRefresh);
    document.querySelector('#doctor-search-button')?.addEventListener('click', refreshDoctors);
    refreshDoctors();
    refreshDepartments();
    doctorRefreshTimer = window.setInterval(() => {
      refreshDoctors();
      refreshDepartments();
    }, 15000);
    window.addEventListener('beforeunload', () => window.clearInterval(doctorRefreshTimer));
  }

  const authQuery = new URLSearchParams(window.location.search);
  const continuationDoctorId = authQuery.get('doctorId');
  const validContinuationDoctorId =
    continuationDoctorId && /^[1-9]\d*$/.test(continuationDoctorId);
  const continuationToAppointment = authQuery.get('next') === 'appointment';
  const authSwitchLink = document.querySelector('.auth-switch a');
  if (authSwitchLink && (validContinuationDoctorId || continuationToAppointment)) {
    const authSwitchUrl = new URL(authSwitchLink.href, window.location.origin);
    if (validContinuationDoctorId) {
      authSwitchUrl.searchParams.set('doctorId', continuationDoctorId);
    }
    if (continuationToAppointment) authSwitchUrl.searchParams.set('next', 'appointment');
    authSwitchLink.href = authSwitchUrl.href;
  }

  document.querySelectorAll('[data-auth-form]').forEach((form) => {
    const feedback = form.querySelector('[data-form-feedback]');
    const submitButton = form.querySelector('button[type="submit"]');
    const confirmPassword = form.querySelector('#register-confirm-password');
    const password = form.querySelector('#register-password');

    const validatePasswordConfirmation = () => {
      if (confirmPassword && password) {
        confirmPassword.setCustomValidity(
          confirmPassword.value === password.value ? '' : 'Passwords do not match.'
        );
      }
    };
    confirmPassword?.addEventListener('input', validatePasswordConfirmation);
    password?.addEventListener('input', validatePasswordConfirmation);

    form.addEventListener('submit', async (event) => {
      event.preventDefault();
      feedback.classList.remove('is-error');
      validatePasswordConfirmation();

      if (!form.reportValidity()) {
        feedback.textContent = 'Check the highlighted fields and try again.';
        feedback.classList.add('is-error');
        return;
      }

      submitButton.disabled = true;
      feedback.textContent = '';

      try {
        const csrfToken = await requestCsrfToken();
        let response;
        if (form.dataset.authForm === 'login') {
          const formData = new URLSearchParams();
          formData.set('email', form.elements.email.value.trim());
          formData.set('password', form.elements.password.value);
          formData.set('_csrf', csrfToken);
          response = await fetch('/api/auth/login', {
            method: 'POST',
            credentials: 'same-origin',
            headers: { 'Content-Type': 'application/x-www-form-urlencoded;charset=UTF-8' },
            body: formData
          });
        } else {
          response = await fetch('/api/auth/register', {
            method: 'POST',
            credentials: 'same-origin',
            headers: {
              'Content-Type': 'application/json',
              'X-XSRF-TOKEN': csrfToken
            },
            body: JSON.stringify({
              fullName: form.elements.name.value.trim(),
              email: form.elements.email.value.trim(),
              mobileNumber: form.elements.mobileNumber.value.trim(),
              password: form.elements.password.value,
              confirmPassword: form.elements.confirmPassword.value
            })
          });
        }

        const payload = await readApiResponse(response);
        if (form.dataset.authForm === 'login') {
          const destination = new URL(payload.redirectUrl, window.location.origin);
          if (payload.role === 'PATIENT') {
            if (validContinuationDoctorId) {
              destination.searchParams.set('doctorId', continuationDoctorId);
            }
            if (validContinuationDoctorId || continuationToAppointment) {
              destination.hash = 'book-appointment';
            }
          }
          window.location.assign(destination.href);
          return;
        }

        form.reset();
        feedback.textContent = payload.message;
      } catch (error) {
        feedback.textContent = error instanceof Error
          ? error.message
          : 'Unable to reach Care360 AI. Please try again.';
        feedback.classList.add('is-error');
      } finally {
        submitButton.disabled = false;
      }
    });
  });

  document.querySelectorAll('[data-password-toggle]').forEach((button) => {
    button.addEventListener('click', () => {
      const input = document.getElementById(button.dataset.passwordToggle);
      if (!input) return;
      const showPassword = input.type === 'password';
      input.type = showPassword ? 'text' : 'password';
      button.textContent = showPassword ? 'Hide' : 'Show';
      button.setAttribute('aria-label', showPassword ? 'Hide password' : 'Show password');
    });
  });

  document.querySelectorAll('[data-logout]').forEach((button) => {
    button.addEventListener('click', async () => {
      const feedback = document.querySelector('[data-dashboard-feedback]');
      button.disabled = true;
      if (feedback) feedback.textContent = '';

      try {
        const csrfToken = await requestCsrfToken();
        const formData = new URLSearchParams();
        formData.set('_csrf', csrfToken);
        const response = await fetch('/api/auth/logout', {
          method: 'POST',
          credentials: 'same-origin',
          headers: { 'Content-Type': 'application/x-www-form-urlencoded;charset=UTF-8' },
          body: formData
        });
        await readApiResponse(response);
        window.location.assign('/login.html');
      } catch (error) {
        button.disabled = false;
        if (feedback) {
          feedback.textContent = error instanceof Error
            ? error.message
            : 'Unable to log out. Please try again.';
          feedback.classList.add('is-error');
        }
      }
    });
  });

  const dashboardName = document.querySelector('[data-user-name]');
  if (dashboardName) {
    fetch('/api/auth/me', { credentials: 'same-origin' })
      .then(async (response) => {
        if (response.status === 401) {
          window.location.assign('/login.html');
          return null;
        }
        return readApiResponse(response);
      })
      .then((user) => {
        if (user) dashboardName.textContent = ` ${user.fullName}`;
      })
      .catch(() => {
        const feedback = document.querySelector('[data-dashboard-feedback]');
        if (feedback) {
          feedback.textContent = 'Unable to load account details. Please refresh the page.';
          feedback.classList.add('is-error');
        }
      });
  }

  document.querySelectorAll('[data-current-year]').forEach((element) => {
    element.textContent = String(new Date().getFullYear());
  });
})();
