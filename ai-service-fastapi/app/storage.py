import io
import logging
from typing import Optional, Tuple

from minio import Minio

from app.config import Settings

logger = logging.getLogger(__name__)


class MinioStorage:
    def __init__(self, settings: Settings) -> None:
        self.client = Minio(
            endpoint=settings.minio_endpoint,
            access_key=settings.minio_access_key,
            secret_key=settings.minio_secret_key,
            secure=settings.minio_secure,
        )
        self.images_bucket = settings.minio_images_bucket
        self.gradcam_bucket = settings.minio_gradcam_bucket

    def download_image(self, bucket: str, key: str) -> Tuple[bytes, Optional[str]]:
        """Download image bytes from MinIO and extract original-filename metadata (if present)."""
        original_filename: Optional[str] = None
        try:
            stat = self.client.stat_object(bucket, key)
            if stat.metadata:
                for k, v in stat.metadata.items():
                    if k.lower() in ("x-amz-meta-original-filename", "original-filename"):
                        original_filename = v
                        break
        except Exception as exc:
            logger.warning("Could not read metadata for %s/%s: %s", bucket, key, exc)

        response = self.client.get_object(bucket, key)
        try:
            data = response.read()
        finally:
            response.close()
            response.release_conn()
        return data, original_filename

    def upload_gradcam(self, bucket: str, key: str, jpeg_bytes: bytes) -> None:
        stream = io.BytesIO(jpeg_bytes)
        self.client.put_object(
            bucket_name=bucket,
            object_name=key,
            data=stream,
            length=len(jpeg_bytes),
            content_type="image/jpeg",
        )
