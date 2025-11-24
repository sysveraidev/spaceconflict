package com.spaceconflict.shared.net;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.util.Base64;

/**
 * Helper for encoding and decoding {@link NetworkMessage} instances using Java serialization.
 */
public final class MessageSerializer {

    private MessageSerializer() {
        // Utility class.
    }

    public static String serialize(NetworkMessage message) {
        try (ByteArrayOutputStream byteStream = new ByteArrayOutputStream();
             ObjectOutputStream objectStream = new ObjectOutputStream(byteStream)) {
            objectStream.writeObject(message);
            objectStream.flush();
            return Base64.getEncoder().encodeToString(byteStream.toByteArray());
        } catch (IOException e) {
            throw new IllegalStateException("Failed to serialize message " + message.getMessageType(), e);
        }
    }

    public static <T extends NetworkMessage> T deserialize(String payload, Class<T> type) {
        NetworkMessage message = deserialize(payload);
        if (!type.isInstance(message)) {
            throw new IllegalArgumentException("Payload contains " + message.getClass().getSimpleName()
                    + " but " + type.getSimpleName() + " was requested");
        }
        return type.cast(message);
    }

    public static NetworkMessage deserialize(String payload) {
        byte[] data;
        try {
            data = Base64.getDecoder().decode(payload);
        } catch (IllegalArgumentException e) {
            throw new IllegalStateException("Payload was not valid Base64 data", e);
        }

        try (ObjectInputStream inputStream = new ObjectInputStream(new ByteArrayInputStream(data))) {
            Object object = inputStream.readObject();
            if (object instanceof NetworkMessage message) {
                return message;
            }
            throw new IllegalStateException("Deserialized payload to unexpected type: " + object);
        } catch (IOException | ClassNotFoundException e) {
            throw new IllegalStateException("Failed to deserialize payload to NetworkMessage", e);
        }
    }
}
