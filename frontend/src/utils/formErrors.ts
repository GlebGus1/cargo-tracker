import type { FormInstance } from 'antd';
import { fieldErrors } from '../api/client';

/**
 * Ошибки серверной валидации (HTTP 422) перекладываем прямо на поля формы
 * Ant Design — пользователь видит, какое поле не прошло проверку на бэкенде.
 */
export function applyFieldErrors(form: FormInstance, error: unknown): void {
  const fields = Object.entries(fieldErrors(error)).map(([name, message]) => ({
    name,
    errors: [message],
  }));
  if (fields.length > 0) {
    form.setFields(fields);
  }
}
