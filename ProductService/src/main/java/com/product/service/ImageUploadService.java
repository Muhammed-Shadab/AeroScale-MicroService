package com.product.service;

import com.cloudinary.Cloudinary;
import com.cloudinary.utils.ObjectUtils;
import com.product.exception.ImageUploadException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.util.Map;

@Service
@RequiredArgsConstructor
@Slf4j
public class ImageUploadService {

    private final Cloudinary cloudinary;

    public String saveImage(MultipartFile file) {
        try {
            Map<?, ?> result = cloudinary.uploader().upload(file.getBytes(), ObjectUtils.emptyMap());
            Object secureUrl = result.get("secure_url");

            if (!(secureUrl instanceof String url) || url.isBlank()) {
                throw new ImageUploadException("Cloudinary did not return a valid image URL.");
            }

            return url;
        } catch (ImageUploadException ex) {
            throw ex;
        } catch (Exception ex) {
            log.error("Cloudinary image upload failed", ex);
            throw new ImageUploadException("Unable to upload product image.", ex);
        }
    }
}
