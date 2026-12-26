package com.dynamika.buildwise.workforce.controller;

import com.dynamika.buildwise.workforce.dto.SafetyInspectionResponse;
import com.dynamika.buildwise.workforce.service.SafetyInspectionService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.Iterator;
import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.util.unit.DataSize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/workers/safety-inspections")
@Tag(name = "Safety inspections", description = "Analyse locale et indicative des EPI sur une photo")
public class SafetyInspectionController {
    private static final long MAX_BYTES = DataSize.ofMegabytes(5).toBytes();
    private static final long MAX_PIXELS = 25_000_000;

    private final SafetyInspectionService service;

    public SafetyInspectionController(SafetyInspectionService service) {
        this.service = service;
    }

    @PostMapping(value = "/analyze", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Operation(summary = "Analyser une photo de chantier", description = "Aucune photo ni analyse n'est conservée.")
    public SafetyInspectionResponse analyze(@RequestParam("file") MultipartFile file,
                                            @RequestHeader(name = "Authorization", required = false) String authorization) throws IOException {
        String mediaType = file.getContentType();
        if (file.isEmpty() || file.getSize() > MAX_BYTES) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Choisissez une image de 5 Mo maximum.");
        }
        if (!MediaType.IMAGE_JPEG_VALUE.equals(mediaType) && !MediaType.IMAGE_PNG_VALUE.equals(mediaType)) {
            throw new ResponseStatusException(HttpStatus.UNSUPPORTED_MEDIA_TYPE, "Formats acceptés : JPEG et PNG.");
        }

        byte[] image = file.getBytes();
        validateImage(image, mediaType);
        return service.analyze(image, mediaType, authorization);
    }

    private static void validateImage(byte[] image, String mediaType) throws IOException {
        boolean jpeg = MediaType.IMAGE_JPEG_VALUE.equals(mediaType)
                && image.length >= 3
                && (image[0] & 0xff) == 0xff && (image[1] & 0xff) == 0xd8 && (image[2] & 0xff) == 0xff;
        boolean png = MediaType.IMAGE_PNG_VALUE.equals(mediaType)
                && image.length >= 8
                && (image[0] & 0xff) == 0x89 && image[1] == 0x50 && image[2] == 0x4e && image[3] == 0x47
                && image[4] == 0x0d && image[5] == 0x0a && image[6] == 0x1a && image[7] == 0x0a;
        if (!jpeg && !png) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Le contenu du fichier n'est pas une image JPEG ou PNG valide.");
        }

        try (ImageInputStream input = ImageIO.createImageInputStream(new ByteArrayInputStream(image))) {
            if (input == null) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Image illisible ou corrompue.");
            }
            Iterator<ImageReader> readers = ImageIO.getImageReaders(input);
            if (!readers.hasNext()) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Image illisible ou corrompue.");
            }
            ImageReader reader = readers.next();
            try {
                reader.setInput(input, true, true);
                long pixels = (long) reader.getWidth(0) * reader.getHeight(0);
                if (pixels <= 0 || pixels > MAX_PIXELS) {
                    throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                            "La résolution de l'image dépasse la limite de 25 mégapixels.");
                }
            } finally {
                reader.dispose();
            }
        } catch (ResponseStatusException e) {
            throw e;
        } catch (IOException | IllegalArgumentException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Image illisible ou corrompue.", e);
        }
    }
}
