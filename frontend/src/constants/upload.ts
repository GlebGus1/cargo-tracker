/**
 * Лимиты загрузки фото — зеркало настроек бэкенда (application.properties):
 * `app.photo.max-per-item`, `app.photo.max-width`, `app.photo.max-source-bytes`.
 *
 * Нужны только подсказками в интерфейсе: настоящие проверки делает сервер,
 * поэтому при изменении лимитов правим и тут, и в `application.properties`.
 */
export const MAX_PHOTOS_PER_ITEM = 12;
export const MAX_PHOTO_WIDTH_PX = 800;
export const MAX_PHOTO_SOURCE_BYTES = 10 * 1024 * 1024;

/** До этого размера Ant Design Upload не станет показывать предупреждение. */
export const PHOTO_ACCEPT = 'image/png,image/jpeg,image/jpg,image/webp,image/gif';
