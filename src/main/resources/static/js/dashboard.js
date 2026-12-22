(() => {
  const dashboard = document.body.dataset.dashboard;
  if (!dashboard) return;

  const REQUEST_TIMEOUT_MS = 15000;
  const feedback = document.querySelector('[data-dashboard-feedback]');
  let patientRenderSequence = 0;
  let doctorRequestSequence = 0;
  let doctorSearchTimer;
  let requestedDoctorId = new URLSearchParams(window.location.search).get('doctorId') || '';

  const fetchWithTimeout = async (path, options = {}) => {
    const controller = new AbortController();
    const timeout = window.setTimeout(() => controller.abort(), REQUEST_TIMEOUT_MS);
    try {
      return await fetch(path, {
        ...options,
        credentials: 'same-origin',
        signal: controller.signal
      });
    } catch (error) {
      if (error?.name === 'AbortError') {
        throw new Error('The request timed out. Please try again.');
      }
      if (error instanceof TypeError) {
        throw new Error('Unable to reach Care360 AI. Check your connection and try again.');
      }
      throw error;
    } finally {
      window.clearTimeout(timeout);
    }
  };

  const csrfToken = async () => {
    const response = await fetchWithTimeout('/api/auth/csrf');
    const payload = await response.json();
    if (!response.ok || !payload.token) {
      throw new Error('Unable to start a secure request. Reload the page and try again.');
    }
    return payload.token;
  };

  const api = async (path, options = {}) => {
    const method = options.method || 'GET';
    const headers = new Headers(options.headers || {});
    if (method !== 'GET') {
      headers.set('X-XSRF-TOKEN', await csrfToken());
      if (options.body) headers.set('Content-Type', 'application/json');
    }
    const response = await fetchWithTimeout(path, {
      ...options,
      method,
      headers
    });
    const contentType = response.headers.get('content-type') || '';
    const payload = contentType.includes('application/json') ? await response.json() : null;
    if (response.status === 401) {
      window.location.assign('/login.html');
      throw new Error('Your session has ended. Please sign in again.');
    }
    if (!response.ok) {
      throw new Error(payload?.message || 'The request could not be completed.');
    }
    return payload;
  };

  const setFeedback = (message, isError = false, target = feedback) => {
    if (!target) return;
    target.textContent = message;
    target.classList.toggle('is-error', isError);
  };

  const element = (tag, className, text) => {
    const node = document.createElement(tag);
    if (className) node.className = className;
    if (text !== undefined && text !== null) node.textContent = text;
    return node;
  };

  const renderLoadError = (container, message, retry) => {
    container.replaceChildren();
    const state = element('div', 'empty-state');
    state.append(element('p', '', message));
    if (retry) state.append(button('Try again', 'button button-outline button-small', retry));
    container.append(state);
  };

  const button = (text, className, action) => {
    const node = element('button', className, text);
    node.type = 'button';
    node.addEventListener('click', action);
    return node;
  };

  const formatDate = (value, includeTime = true) => {
    if (!value) return 'Not scheduled';
    const date = new Date(value);
    return new Intl.DateTimeFormat(undefined, includeTime
      ? { dateStyle: 'medium', timeStyle: 'short' }
      : { dateStyle: 'medium' }).format(date);
  };

  const initials = (name = '') => name.split(/\s+/).filter(Boolean).slice(0, 2)
    .map((part) => part[0].toUpperCase()).join('') || '--';
  const doctorDisplayName = (name) =>
    `Dr. ${name.replace(/^(?:(?:dr\.\s*)|(?:dr\s+))+/i, '').trim()}`;

  const loadIdentity = async () => {
    const user = await api('/api/auth/me');
    document.querySelectorAll('[data-user-name]').forEach((node) => {
      node.textContent = user.fullName;
    });
    document.querySelectorAll('[data-sidebar-name]').forEach((node) => {
      node.textContent = user.fullName;
    });
    document.querySelectorAll('[data-avatar-initials]').forEach((node) => {
      node.textContent = initials(user.fullName);
    });
    const profileForm = document.querySelector('[data-profile-form]');
    if (profileForm) {
      profileForm.elements.fullName.value = user.fullName;
      profileForm.elements.email.value = user.email;
      profileForm.elements.mobileNumber.value = user.mobileNumber;
    }
    return user;
  };

  const renderPatient = async () => {
    const renderSequence = ++patientRenderSequence;
    doctorRequestSequence += 1;
    window.clearTimeout(doctorSearchTimer);
    const payload = await api('/api/patient/dashboard');
    if (renderSequence !== patientRenderSequence) return;
    const profileForm = document.querySelector('[data-profile-form]');
    const profile = payload.profile;
    profileForm.elements.fullName.value = profile.fullName;
    profileForm.elements.email.value = profile.email;
    profileForm.elements.mobileNumber.value = profile.mobileNumber;
    document.querySelector('[data-upcoming-count]').textContent = String(payload.upcomingAppointments.length);
    document.querySelector('[data-notification-state]').textContent =
      payload.notificationsPending ? 'Pending' : 'Ready';

    const next = payload.upcomingAppointments
      .filter((appointment) => appointment.status === 'BOOKED' || appointment.status === 'IN_PROGRESS')
      .sort((a, b) => new Date(a.scheduledAt) - new Date(b.scheduledAt))[0];
    document.querySelector('[data-next-appointment]').textContent = next
      ? formatDate(next.scheduledAt)
      : 'None scheduled';
    document.querySelector('[data-next-doctor]').textContent = next
      ? doctorDisplayName(next.doctorName)
      : 'Choose a doctor to get started';

    const departments = document.querySelector('[data-department-filter]');
    departments.replaceChildren(new Option('All departments', ''));
    payload.departments.forEach((department) => {
      const option = element('option', '', department.name);
      option.value = department.id;
      departments.append(option);
    });
    let doctors = payload.doctors;
    const results = document.querySelector('[data-doctor-results]');
    const selectedDoctor = document.querySelector('[data-selected-doctor]');
    const bookingButton = document.querySelector('[data-booking-form] button[type="submit"]');

    const renderDoctors = (list) => {
      results.replaceChildren();
      if (!list.length) {
        results.append(element('p', 'empty-state', 'No doctors match those filters.'));
        return;
      }
      list.forEach((doctor) => {
        const card = element('article', 'doctor-result-card');
        card.append(element('span', 'doctor-result-avatar', initials(doctor.fullName)));
        const details = element('div', 'doctor-result-details');
        details.append(
          element('strong', '', doctorDisplayName(doctor.fullName)),
          element('span', '', doctor.department),
          element('small', doctor.available ? 'status-available' : 'status-unavailable',
            doctor.available ? 'Accepting appointments' : 'Currently unavailable')
        );
        card.append(details);
        const choose = button('Select', 'button button-outline button-small', () => {
          if (!doctor.available) return;
          document.querySelector('[data-selected-doctor]').value = String(doctor.id);
          document.querySelector('[data-selected-doctor]').dispatchEvent(
            new Event('change', { bubbles: true })
          );
          document.querySelector('[data-booking-form]').scrollIntoView({ behavior: 'smooth', block: 'center' });
        });
        choose.disabled = !doctor.available;
        card.append(choose);
        results.append(card);
      });
    };

    const renderDoctorOptions = (list, preferredValue = '') => {
      selectedDoctor.replaceChildren(new Option(
        list.length ? 'Choose a doctor above' : 'No doctors match those filters.',
        ''
      ));
      list.forEach((doctor) => {
        const option = new Option(`${doctorDisplayName(doctor.fullName)} · ${doctor.department}`, doctor.id);
        option.disabled = !doctor.available;
        selectedDoctor.append(option);
      });
      if (preferredValue && list.some((doctor) => String(doctor.id) === preferredValue)) {
        selectedDoctor.value = preferredValue;
      }
      const hasAvailableDoctors = list.some((doctor) => doctor.available);
      selectedDoctor.disabled = !hasAvailableDoctors;
      const currentSelection = list.find((doctor) => String(doctor.id) === selectedDoctor.value);
      bookingButton.disabled = !currentSelection || !currentSelection.available;
    };
    selectedDoctor.onchange = () => {
      const currentSelection = doctors.find((doctor) => String(doctor.id) === selectedDoctor.value);
      bookingButton.disabled = !currentSelection || !currentSelection.available;
    };

    const refreshDoctors = async () => {
      const requestSequence = ++doctorRequestSequence;
      const previousSelection = selectedDoctor.value;
      const search = document.querySelector('[data-doctor-search]').value.trim();
      const departmentId = departments.value;
      const query = new URLSearchParams();
      if (search) query.set('name', search);
      if (departmentId) query.set('departmentId', departmentId);
      results.setAttribute('aria-busy', 'true');
      results.replaceChildren(element('p', 'empty-state', 'Loading available doctors…'));
      selectedDoctor.replaceChildren(new Option('Loading available doctors…', ''));
      selectedDoctor.disabled = true;
      bookingButton.disabled = true;
      try {
        doctors = await api(`/api/patient/doctors?${query.toString()}`);
        if (renderSequence !== patientRenderSequence
            || requestSequence !== doctorRequestSequence) return;
        renderDoctors(doctors);
        renderDoctorOptions(doctors, previousSelection);
      } catch (error) {
        if (renderSequence !== patientRenderSequence
            || requestSequence !== doctorRequestSequence) return;
        renderLoadError(
          results,
          `Unable to load doctors: ${error.message}`,
          refreshDoctors
        );
        selectedDoctor.replaceChildren(new Option('Doctors unavailable. Try again above.', ''));
        selectedDoctor.disabled = true;
        bookingButton.disabled = true;
      } finally {
        if (renderSequence === patientRenderSequence
            && requestSequence === doctorRequestSequence) {
          results.removeAttribute('aria-busy');
        }
      }
    };

    const scheduleDoctorRefresh = () => {
      window.clearTimeout(doctorSearchTimer);
      doctorSearchTimer = window.setTimeout(refreshDoctors, 180);
    };
    document.querySelector('[data-doctor-search]').oninput = () => {
      scheduleDoctorRefresh();
    };
    departments.onchange = scheduleDoctorRefresh;
    renderDoctors(doctors);
    renderDoctorOptions(doctors, requestedDoctorId || selectedDoctor.value);
    if (requestedDoctorId) {
      const requestedDoctor = doctors.find((doctor) => String(doctor.id) === requestedDoctorId);
      const bookingFeedback = document.querySelector('[data-booking-feedback]');
      if (!requestedDoctor) {
        setFeedback(
          'That doctor is no longer active. Choose another doctor to continue.',
          true,
          bookingFeedback
        );
      } else if (!requestedDoctor.available) {
        setFeedback(
          'That doctor is currently unavailable. Choose an available doctor to book.',
          true,
          bookingFeedback
        );
      }
      requestedDoctorId = '';
    }

    const upcoming = document.querySelector('[data-upcoming-list]');
    upcoming.replaceChildren();
    if (!payload.upcomingAppointments.length) {
      upcoming.append(element('p', 'empty-state', 'No upcoming appointments. Book a visit with a doctor to see it here.'));
    }
    payload.upcomingAppointments.forEach((appointment) => {
      const card = element('article', 'appointment-card');
      const title = element('div', 'appointment-card-main');
      title.append(
        element('span', 'section-kicker', appointment.status.replace('_', ' ')),
        element('h3', '', doctorDisplayName(appointment.doctorName)),
        element('p', '', formatDate(appointment.scheduledAt))
      );
      const tokenCard = element('div', 'token-display');
      tokenCard.append(element('small', '', 'DIGITAL TOKEN'), element('strong', '', appointment.token));
      const queue = element('div', 'appointment-queue');
      queue.append(
        element('span', '', appointment.queuePosition === null
          ? 'Queue position will be available on the appointment date'
          : `Queue position ${appointment.queuePosition}`),
        element('strong', '', appointment.estimatedWaitMinutes === null
          ? 'Wait estimate unavailable'
          : `Estimated wait ${appointment.estimatedWaitMinutes} min`)
      );
      const actions = element('div', 'appointment-actions');
      if (appointment.status === 'BOOKED') {
        actions.append(
          button('Reschedule', 'button button-outline button-small', () => openReschedule(appointment.id)),
          button('Cancel appointment', 'text-button', () => cancelAppointment(appointment.id))
        );
      }
      card.append(title, tokenCard, queue, actions);
      upcoming.append(card);
    });

    const history = document.querySelector('[data-history-list]');
    history.replaceChildren();
    if (!payload.appointmentHistory.length) {
      history.append(element('p', 'empty-state', 'Completed or cancelled appointments will appear here.'));
    }
    payload.appointmentHistory.forEach((appointment) => {
      const row = element('article', 'history-row');
      row.append(
        element('div', '', doctorDisplayName(appointment.doctorName)),
        element('span', '', formatDate(appointment.scheduledAt)),
        element('span', 'status-chip', appointment.status)
      );
      history.append(row);
    });
  };

  const renderDoctor = async () => {
    const payload = await api('/api/doctor/dashboard');
    document.querySelector('[data-today-total]').textContent = String(payload.todayAppointments.length);
    document.querySelector('[data-waiting-count]').textContent = String(payload.waitingPatients);
    document.querySelector('[data-completed-count]').textContent = String(payload.completedToday);
    document.querySelector('[data-availability-label]').textContent =
      payload.available ? 'You are available' : 'You are unavailable';
    const availabilityButton = document.querySelector('[data-availability-toggle]');
    availabilityButton.textContent = payload.available ? 'Set unavailable' : 'Set available';
    availabilityButton.onclick = async () => {
      availabilityButton.disabled = true;
      try {
        await api('/api/doctor/availability', {
          method: 'PATCH',
          body: JSON.stringify({ available: !payload.available })
        });
        await renderDoctor();
      } catch (error) {
        setFeedback(error.message, true);
      } finally {
        availabilityButton.disabled = false;
      }
    };
    document.querySelector('[data-doctor-average]').textContent =
      payload.averageConsultationMinutes === null
        ? 'Average duration will appear after consultations are recorded.'
        : `Average recorded consultation: ${payload.averageConsultationMinutes} minutes over the last 30 days.`;

    const table = document.querySelector('[data-doctor-appointments]');
    table.replaceChildren();
    if (!payload.todayAppointments.length) {
      const row = element('tr');
      row.append(element('td', 'empty-state', 'No appointments scheduled for today.'));
      row.firstElementChild.colSpan = 5;
      table.append(row);
    }
    payload.todayAppointments.forEach((appointment) => {
      const row = element('tr');
      row.append(
        element('td', '', formatDate(appointment.scheduledAt)),
        element('td', '', appointment.patientName),
        element('td', '', appointment.token),
        element('td', '', appointment.status.replace('_', ' '))
      );
      const actionCell = element('td');
      if (appointment.status === 'IN_PROGRESS') {
        actionCell.append(button('Complete', 'button button-primary button-small', async () => {
          try {
            await api(`/api/doctor/appointments/${appointment.id}/complete`, { method: 'POST' });
            await renderDoctor();
          } catch (error) {
            setFeedback(error.message, true);
          }
        }));
      } else if (appointment.status === 'BOOKED') {
        actionCell.append(element('span', 'data-muted', 'In queue'));
      } else {
        actionCell.append(element('span', 'data-muted', '—'));
      }
      row.append(actionCell);
      table.append(row);
    });
    const history = document.querySelector('[data-doctor-history]');
    history.replaceChildren();
    if (!payload.appointmentHistory.length) {
      history.append(element('p', 'empty-state', 'Completed consultations will appear here.'));
    }
    payload.appointmentHistory.slice(0, 20).forEach((appointment) => {
      const row = element('article', 'history-row');
      row.append(
        element('div', '', appointment.patientName),
        element('span', '', formatDate(appointment.scheduledAt)),
        element('span', 'status-chip', 'Completed')
      );
      history.append(row);
    });

    const queue = document.querySelector('[data-doctor-queue]');
    queue.replaceChildren();
    const activeQueue = payload.todayAppointments.filter((visit) =>
      visit.status === 'BOOKED' || visit.status === 'IN_PROGRESS');
    if (!activeQueue.length) {
      queue.append(element('p', 'empty-state', 'No patients are currently waiting.'));
    }
    activeQueue.forEach((appointment) => {
      const card = element('article', 'queue-patient-card');
      card.append(
        element('span', 'queue-position', appointment.queuePosition === null ? '—' : `#${appointment.queuePosition}`),
        element('div', 'queue-patient-details', appointment.patientName),
        element('span', 'token-inline', appointment.token),
        element('span', 'status-chip', appointment.status.replace('_', ' '))
      );
      queue.append(card);
    });

    const nextButton = document.querySelector('[data-call-next]');
    nextButton.disabled = activeQueue.some((visit) => visit.status === 'IN_PROGRESS');
    nextButton.onclick = async () => {
      nextButton.disabled = true;
      try {
        const patient = await api('/api/doctor/queue/next', { method: 'POST' });
        setFeedback(`Consultation started for ${patient.patientName}.`);
        await renderDoctor();
      } catch (error) {
        setFeedback(error.message, true);
        nextButton.disabled = false;
      }
    };
  };

  const renderAdmin = async () => {
    const [payload, accounts, appointments] = await Promise.all([
      api('/api/admin/dashboard'),
      api('/api/admin/users'),
      api('/api/admin/appointments')
    ]);
    document.querySelector('[data-total-patients]').textContent = String(payload.totalPatients);
    document.querySelector('[data-total-doctors]').textContent = String(payload.totalDoctors);
    document.querySelector('[data-total-appointments]').textContent = String(payload.totalAppointments);
    document.querySelector('[data-hospital-queue-count]').textContent = String(payload.waitingPatients);
    const waitAnalytics = document.querySelector('[data-admin-wait-analytics]');
    waitAnalytics.textContent = payload.averageWaitMinutes === null
      ? 'Waiting-time estimate is pending recorded consultation durations.'
      : `Estimated average wait for today's active queue: ${payload.averageWaitMinutes} minutes, based on recent completed consultations.`;

    const departments = document.querySelector('[data-admin-departments]');
    departments.replaceChildren();
    if (!payload.departments.length) {
      departments.append(element('p', 'empty-state', 'No departments have been added yet.'));
    }
    payload.departments.forEach((department) => {
      const card = element('div', 'department-admin-card');
      card.append(element('strong', '', department.name));
      if (department.description) card.append(element('span', '', department.description));
      departments.append(card);
    });

    const queue = document.querySelector('[data-admin-queue]');
    queue.replaceChildren();
    if (!payload.hospitalQueue.length) {
      const row = element('tr');
      row.append(element('td', 'empty-state', "No patients are in today's queue."));
      row.firstElementChild.colSpan = 5;
      queue.append(row);
    }
    payload.hospitalQueue.forEach((appointment) => {
      const row = element('tr');
      row.append(
        element('td', '', appointment.token),
        element('td', '', appointment.patientName),
        element('td', '', doctorDisplayName(appointment.doctorName)),
        element('td', '', formatDate(appointment.scheduledAt)),
        element('td', '', appointment.status.replace('_', ' '))
      );
      queue.append(row);
    });

    const appointmentTable = document.querySelector('[data-admin-appointments]');
    appointmentTable.replaceChildren();
    if (!appointments.length) {
      const row = element('tr');
      row.append(element('td', 'empty-state', 'No appointments have been recorded.'));
      row.firstElementChild.colSpan = 7;
      appointmentTable.append(row);
    }
    appointments.forEach((appointment) => {
      const row = element('tr');
      row.append(
        element('td', '', appointment.token),
        element('td', '', appointment.patientName),
        element('td', '', doctorDisplayName(appointment.doctorName)),
        element('td', '', formatDate(appointment.scheduledAt)),
        element('td', '', appointment.reason),
        element('td', 'status-chip', appointment.status.replace('_', ' '))
      );
      const actionCell = element('td');
      if (appointment.status === 'BOOKED') {
        actionCell.append(button('Reschedule', 'button button-outline button-small', () => {
          const dialog = document.querySelector('[data-admin-reschedule-dialog]');
          const form = document.querySelector('[data-admin-reschedule-form]');
          form.elements.appointmentId.value = appointment.id;
          form.elements.scheduledAt.min = new Date(Date.now() - new Date().getTimezoneOffset() * 60000)
            .toISOString().slice(0, 16);
          dialog.showModal();
        }));
        actionCell.append(button('Cancel', 'button button-outline button-small', async (event) => {
          if (!window.confirm(`Cancel appointment ${appointment.token}?`)) return;
          const actionButton = event.currentTarget;
          actionButton.disabled = true;
          try {
            await api(`/api/admin/appointments/${appointment.id}/cancel`, { method: 'PATCH' });
            setFeedback(`Appointment ${appointment.token} cancelled.`);
            await renderAdmin();
          } catch (error) {
            setFeedback(error.message, true);
            actionButton.disabled = false;
          }
        }));
      } else {
        actionCell.append(element('span', 'data-muted', '—'));
      }
      row.append(actionCell);
      appointmentTable.append(row);
    });

    const accountTable = document.querySelector('[data-admin-accounts]');
    accountTable.replaceChildren();
    accounts.forEach((account) => {
      const row = element('tr');
      row.append(
        element('td', '', account.fullName),
        element('td', '', account.email),
        element('td', '', account.role)
      );
      const departmentCell = element('td');
      if (account.role === 'DOCTOR') {
        const select = element('select', 'table-select');
        select.setAttribute('aria-label', `Department for ${account.fullName}`);
        select.append(new Option('Unassigned', ''));
        payload.departments.forEach((department) => select.append(new Option(department.name, department.id)));
        select.value = account.departmentId ? String(account.departmentId) : '';
        departmentCell.append(select);
        const assign = button('Assign', 'text-button', async () => {
          if (!select.value) return;
          assign.disabled = true;
          try {
            await api(`/api/admin/doctors/${account.id}/departments/${select.value}`, { method: 'PATCH' });
            setFeedback(`Department updated for ${account.fullName}.`);
          } catch (error) {
            setFeedback(error.message, true);
          } finally {
            assign.disabled = false;
          }
        });
        departmentCell.append(assign);
      } else {
        departmentCell.append(element('span', 'data-muted', '—'));
      }
      row.append(departmentCell);
      const availabilityCell = element('td');
      if (account.role === 'DOCTOR') {
        availabilityCell.append(button(
          account.available ? 'Available' : 'Unavailable',
          `button button-outline button-small${account.available ? '' : ' is-unavailable'}`,
          async (event) => {
            const actionButton = event.currentTarget;
            actionButton.disabled = true;
            try {
              await api(`/api/admin/doctors/${account.id}/availability`, {
                method: 'PATCH',
                body: JSON.stringify({ available: !account.available })
              });
              setFeedback(`Availability updated for ${account.fullName}.`);
              await renderAdmin();
            } catch (error) {
              setFeedback(error.message, true);
              actionButton.disabled = false;
            }
          }
        ));
      } else {
        availabilityCell.append(element('span', 'data-muted', '—'));
      }
      row.append(availabilityCell);
      row.append(element('td', 'status-chip', account.active ? 'Active' : 'Disabled'));
      const actionCell = element('td');
      if (account.role !== 'ADMIN') {
        actionCell.append(button(account.active ? 'Disable' : 'Enable', 'button button-outline button-small', async () => {
          try {
            await api(`/api/admin/users/${account.id}/status`, {
              method: 'PATCH',
              body: JSON.stringify({ active: !account.active })
            });
            await renderAdmin();
          } catch (error) {
            setFeedback(error.message, true);
          }
        }));
      } else {
        actionCell.append(element('span', 'data-muted', 'Protected'));
      }
      row.append(actionCell);
      accountTable.append(row);
    });
  };

  const openReschedule = (appointmentId) => {
    const dialog = document.querySelector('[data-reschedule-dialog]');
    const form = document.querySelector('[data-reschedule-form]');
    form.elements.appointmentId.value = appointmentId;
    form.elements.scheduledAt.min = new Date(Date.now() - new Date().getTimezoneOffset() * 60000)
      .toISOString().slice(0, 16);
    dialog.showModal();
  };

  const cancelAppointment = async (appointmentId) => {
    if (!window.confirm('Cancel this appointment?')) return;
    try {
      await api(`/api/patient/appointments/${appointmentId}/cancel`, { method: 'PATCH' });
      setFeedback('Appointment cancelled.');
      await renderPatient();
    } catch (error) {
      setFeedback(error.message, true);
    }
  };

  const showPatientLoadError = (error) => {
    setFeedback(error.message, true);
    const doctorSelect = document.querySelector('[data-selected-doctor]');
    doctorSelect.replaceChildren(new Option('Doctors unavailable. Retry loading.', ''));
    doctorSelect.disabled = true;
    document.querySelector('[data-booking-form] button[type="submit"]').disabled = true;
    const retry = async () => {
      try {
        await loadIdentity();
        await renderPatient();
      } catch (retryError) {
        showPatientLoadError(retryError);
      }
    };
    renderLoadError(
      document.querySelector('[data-doctor-results]'),
      `Unable to load doctors: ${error.message}`,
      retry
    );
    renderLoadError(
      document.querySelector('[data-upcoming-list]'),
      `Unable to load appointments: ${error.message}`,
      retry
    );
    renderLoadError(
      document.querySelector('[data-history-list]'),
      `Unable to load appointment history: ${error.message}`,
      retry
    );
  };

  const bindPatientForms = () => {
    const bookingForm = document.querySelector('[data-booking-form]');
    bookingForm.addEventListener('submit', async (event) => {
      event.preventDefault();
      const buttonNode = bookingForm.querySelector('button[type="submit"]');
      const formFeedback = bookingForm.querySelector('[data-booking-feedback]');
      buttonNode.disabled = true;
      try {
        const scheduledAt = bookingForm.elements.scheduledAt.value;
        const result = await api('/api/patient/appointments', {
          method: 'POST',
          body: JSON.stringify({
            doctorId: Number(bookingForm.elements.doctorId.value),
            scheduledAt,
            reason: bookingForm.elements.reason.value.trim()
          })
        });
        bookingForm.reset();
        setFeedback(`Appointment booked. Your token is ${result.token}.`);
        await renderPatient();
      } catch (error) {
        setFeedback(error.message, true, formFeedback);
      } finally {
        buttonNode.disabled = false;
      }
    });

    const profileForm = document.querySelector('[data-profile-form]');
    profileForm.addEventListener('submit', async (event) => {
      event.preventDefault();
      const formFeedback = profileForm.querySelector('[data-profile-feedback]');
      try {
        const profile = await api('/api/patient/profile', {
          method: 'PUT',
          body: JSON.stringify({
            fullName: profileForm.elements.fullName.value.trim(),
            mobileNumber: profileForm.elements.mobileNumber.value.trim()
          })
        });
        document.querySelector('[data-user-name]').textContent = profile.fullName;
        document.querySelector('[data-sidebar-name]').textContent = profile.fullName;
        document.querySelector('[data-avatar-initials]').textContent = initials(profile.fullName);
        setFeedback('Your profile has been updated.', false, formFeedback);
      } catch (error) {
        setFeedback(error.message, true, formFeedback);
      }
    });

    const dialog = document.querySelector('[data-reschedule-dialog]');
    dialog.querySelector('[data-dialog-close]').addEventListener('click', () => dialog.close());
    dialog.querySelector('[data-reschedule-form]').addEventListener('submit', async (event) => {
      event.preventDefault();
      const form = event.currentTarget;
      const formFeedback = form.querySelector('[data-reschedule-feedback]');
      try {
        await api(`/api/patient/appointments/${form.elements.appointmentId.value}/reschedule`, {
          method: 'PATCH',
          body: JSON.stringify({ scheduledAt: form.elements.scheduledAt.value })
        });
        dialog.close();
        setFeedback('Appointment rescheduled.');
        await renderPatient();
      } catch (error) {
        setFeedback(error.message, true, formFeedback);
      }
    });
  };

  const bindAdminForms = () => {
    const rescheduleDialog = document.querySelector('[data-admin-reschedule-dialog]');
    const rescheduleForm = document.querySelector('[data-admin-reschedule-form]');
    rescheduleDialog.querySelector('[data-admin-dialog-close]')
      .addEventListener('click', () => rescheduleDialog.close());
    rescheduleForm.addEventListener('submit', async (event) => {
      event.preventDefault();
      const formFeedback = rescheduleForm.querySelector('[data-admin-reschedule-feedback]');
      try {
        const appointmentId = rescheduleForm.elements.appointmentId.value;
        await api(`/api/admin/appointments/${appointmentId}/reschedule`, {
          method: 'PATCH',
          body: JSON.stringify({ scheduledAt: rescheduleForm.elements.scheduledAt.value })
        });
        rescheduleDialog.close();
        setFeedback('Appointment rescheduled.');
        await renderAdmin();
      } catch (error) {
        setFeedback(error.message, true, formFeedback);
      }
    });

    const form = document.querySelector('[data-department-form]');
    form.addEventListener('submit', async (event) => {
      event.preventDefault();
      const formFeedback = form.querySelector('[data-department-feedback]');
      try {
        await api('/api/admin/departments', {
          method: 'POST',
          body: JSON.stringify({
            name: form.elements.name.value.trim(),
            description: form.elements.description.value.trim()
          })
        });
        form.reset();
        setFeedback('Department created.');
        await renderAdmin();
      } catch (error) {
        setFeedback(error.message, true, formFeedback);
      }
    });

    const doctorForm = document.querySelector('[data-doctor-form]');
    doctorForm.addEventListener('submit', async (event) => {
      event.preventDefault();
      const formFeedback = doctorForm.querySelector('[data-doctor-feedback]');
      try {
        await api('/api/admin/users', {
          method: 'POST',
          body: JSON.stringify({
            fullName: doctorForm.elements.fullName.value.trim(),
            email: doctorForm.elements.email.value.trim(),
            mobileNumber: doctorForm.elements.mobileNumber.value.trim(),
            password: doctorForm.elements.password.value,
            role: 'DOCTOR'
          })
        });
        doctorForm.reset();
        setFeedback('Doctor account created.');
        await renderAdmin();
      } catch (error) {
        setFeedback(error.message, true, formFeedback);
      }
    });
  };

  const initialize = async () => {
    try {
      await loadIdentity();
      if (dashboard === 'patient') {
        bindPatientForms();
        const minimum = new Date(Date.now() - new Date().getTimezoneOffset() * 60000)
          .toISOString().slice(0, 16);
        document.querySelector('[data-appointment-time]').min = minimum;
        try {
          await renderPatient();
        } catch (error) {
          showPatientLoadError(error);
        }
      } else if (dashboard === 'doctor') {
        await renderDoctor();
      } else if (dashboard === 'admin') {
        bindAdminForms();
        await renderAdmin();
      }
    } catch (error) {
      if (dashboard === 'patient') showPatientLoadError(error);
      else setFeedback(error.message, true);
    }
  };

  initialize();
})();
