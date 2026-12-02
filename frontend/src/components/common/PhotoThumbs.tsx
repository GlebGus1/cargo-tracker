import { Image, Space } from 'antd';
import { useTranslation } from 'react-i18next';

interface PhotoThumbsProps {
  urls: string[];
  /** Размер миниатюры в пикселях. */
  size?: number;
}

/**
 * Только просмотр фотофиксации: миниатюры + большая листалка
 * (`Image.PreviewGroup`). Используется на публичной странице заказа,
 * где загружать и удалять ничего нельзя.
 */
export function PhotoThumbs({ urls, size = 44 }: PhotoThumbsProps) {
  const { t } = useTranslation();
  const photos = urls ?? [];

  if (photos.length === 0) {
    return <span className="muted">{t('track.noPhotos')}</span>;
  }

  return (
    <Image.PreviewGroup items={photos}>
      <Space size={4} wrap>
        {photos.slice(0, 3).map((url) => (
          <Image
            key={url}
            src={url}
            width={size}
            height={size}
            style={{ objectFit: 'cover', borderRadius: 4 }}
          />
        ))}
        {photos.length > 3 ? <span className="muted nowrap">+{photos.length - 3}</span> : null}
      </Space>
    </Image.PreviewGroup>
  );
}
