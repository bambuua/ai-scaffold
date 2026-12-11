-- 每种已登记用途只保留一张经过校验的公开品牌图片。
CREATE TABLE sys_brand_image (
 slot VARCHAR(32) PRIMARY KEY COMMENT '品牌图片用途',
 media_type VARCHAR(32) NULL COMMENT '重新编码的媒体类型',
 image_bytes MEDIUMBLOB NULL COMMENT '已校验的品牌图片',
 version BIGINT NOT NULL COMMENT '乐观版本',
 updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
 CHECK ((media_type IS NULL) = (image_bytes IS NULL))
) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;
