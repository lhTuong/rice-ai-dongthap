from pydantic_settings import BaseSettings, SettingsConfigDict


class Settings(BaseSettings):
    model_config = SettingsConfigDict(env_file=".env", env_file_encoding="utf-8", extra="ignore")

    app_port: int = 8000
    engine_mode: str = "stub"  # "stub" (GD 2A) | "onnx" (GD 4C Hot-Swap)
    disable_worker: bool = False

    rabbitmq_url: str = "amqp://rice_admin:rice_rabbit_2026@localhost:5672/"
    rabbitmq_prefetch: int = 4

    minio_endpoint: str = "localhost:9000"
    minio_access_key: str = "rice_minio"
    minio_secret_key: str = "rice_minio_2026"
    minio_secure: bool = False
    minio_images_bucket: str = "rice-images"
    minio_gradcam_bucket: str = "rice-gradcam"

    stub_min_delay_ms: int = 300
    stub_max_delay_ms: int = 650


settings = Settings()
