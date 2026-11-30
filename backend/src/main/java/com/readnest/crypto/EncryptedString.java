package com.readnest.crypto;

import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;

/** Put @Convert(converter = EncryptedString.class) on a String field to keep it encrypted in the database. */
@Converter
public class EncryptedString implements AttributeConverter<String, String> {

    @Override
    public String convertToDatabaseColumn(String attribute) {
        return FieldCrypto.encrypt(attribute);
    }

    @Override
    public String convertToEntityAttribute(String dbData) {
        return FieldCrypto.decrypt(dbData);
    }
}
