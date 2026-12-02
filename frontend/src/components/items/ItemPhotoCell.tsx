import { useCallback, useState } from 'react';
import { CameraOutlined, DeleteOutlined } from '@ant-design/icons';
import { App, Button, Image, Popconfirm, Space, Tooltip, Upload } from 'antd';
import type { UploadProps } from 'antd';
import { useTranslation } from 'react-i18next';
import { errorMessage } from '../../api/client';
import { itemApi } from '../../api/item.api';
import type { BatchItemResponse } from '../../api/types';
import {
  MAX_PHOTOS_PER_ITEM,
  MAX_PHOTO_SOURCE_BYTES,
  MAX_PHOTO_WIDTH_PX,
  PHOTO_ACCEPT,
} from '../../constants/upload';

interface ItemPhotoCellProps {
  item: BatchItemResponse;
  readOnly: boolean;
  /** После загрузки/удаления фото перечитываем партию — так проще всего. */
  onChanged(): void;
}

/** Сколько миниатюр показываем в ячейке (остальные — в группе предпросмотра). */
const VISIBLE_THUMBS = 3;

/**
 * Фотофиксация позиции: товар, накладная, весы.
 *
 * Файлы уходят на `POST /api/items/{id}/photos` (multipart), бэкенд сжимает
 * ширину до 800 px и отдаёт готовые ссылки `/api/files/...` — их и показываем.
 * `Image.PreviewGroup` даёт листалку больших фото без своего модального окна.
 */
export function ItemPhotoCell({ item, readOnly, onChanged }: ItemPhotoCellProps) {
  const { message } = App.useApp();
  const { t } = useTranslation();
  const [uploading, setUploading] = useState(false);

  const photos = item.photoUrls ?? [];
  const limitReached = photos.length >= MAX_PHOTOS_PER_ITEM;

  const uploadOne = useCallback(
    async (file: File) => {
      try {
        await itemApi.uploadPhotos(item.id, [file]);
        onChanged();
      } catch (error) {
        message.error(errorMessage(error, t('items.photos.uploadError')));
      }
    },
    [item.id, message, onChanged, t],
  );

  const removePhoto = useCallback(
    async (url?: string) => {
      try {
        await itemApi.deletePhoto(item.id, url);
        message.success(t('items.photos.deleted'));
        onChanged();
      } catch (error) {
        message.error(errorMessage(error, t('items.photos.deleteError')));
      }
    },
    [item.id, message, onChanged, t],
  );

  const uploadProps: UploadProps = {
    accept: PHOTO_ACCEPT,
    multiple: true,
    showUploadList: false,
    disabled: readOnly || limitReached || uploading,
    beforeUpload: (file) => {
      if (file.size > MAX_PHOTO_SOURCE_BYTES) {
        message.warning(t('items.photos.tooLarge', { size: Math.round(file.size / 1024 / 1024) }));
        return Upload.LIST_IGNORE;
      }
      return true;
    },
    customRequest: (options) => {
      setUploading(true);
      void uploadOne(options.file as File).finally(() => {
        setUploading(false);
        options.onSuccess?.({});
      });
    },
  };

  return (
    <Space direction="vertical" size={2} style={{ width: '100%' }}>
      {photos.length === 0 ? (
        <span className="muted">{t('items.photos.none')}</span>
      ) : (
        <Image.PreviewGroup items={photos}>
          <div className="photo-grid">
            {photos.slice(0, VISIBLE_THUMBS).map((url) => (
              <span className="photo-thumb" key={url}>
                <Image src={url} width={44} height={44} style={{ objectFit: 'cover', borderRadius: 4 }} />
                {!readOnly ? (
                  <Button
                    size="small"
                    danger
                    shape="circle"
                    className="photo-remove"
                    icon={<DeleteOutlined />}
                    title={t('items.photos.deleteOne')}
                    onClick={() => void removePhoto(url)}
                  />
                ) : null}
              </span>
            ))}
            {photos.length > VISIBLE_THUMBS ? (
              <span className="muted nowrap">+{photos.length - VISIBLE_THUMBS}</span>
            ) : null}
          </div>
        </Image.PreviewGroup>
      )}

      <Space size={4}>
        <Tooltip
          title={t('items.photos.hint', { max: MAX_PHOTOS_PER_ITEM, width: MAX_PHOTO_WIDTH_PX })}
        >
          <Upload {...uploadProps}>
            <Button size="small" icon={<CameraOutlined />} loading={uploading} disabled={readOnly}>
              {t('items.photos.upload')}
            </Button>
          </Upload>
        </Tooltip>
        {!readOnly && photos.length > 0 ? (
          <Popconfirm
            title={t('items.photos.deleteAll')}
            okText={t('common.delete')}
            cancelText={t('common.cancel')}
            okButtonProps={{ danger: true }}
            onConfirm={() => void removePhoto()}
          >
            <Button size="small" danger type="text" icon={<DeleteOutlined />} />
          </Popconfirm>
        ) : null}
      </Space>
      {limitReached ? <span className="muted">{t('items.photos.maxReached', { max: MAX_PHOTOS_PER_ITEM })}</span> : null}
    </Space>
  );
}
