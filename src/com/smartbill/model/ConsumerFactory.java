package com.smartbill.model;

import com.smartbill.exception.InvalidConsumerTypeException;

/** Factory: turns the chosen type into the right Consumer subclass. */
public final class ConsumerFactory {
    private ConsumerFactory() { }

    public static Consumer create(String type, double sanctionedLoadKw) throws InvalidConsumerTypeException {
        String t = type == null ? "" : type.trim().toUpperCase();
        return switch (t) {
            case "DOMESTIC" -> new DomesticConsumer();
            case "COMMERCIAL" -> new CommercialConsumer();
            case "INDUSTRIAL" -> {
                if (sanctionedLoadKw <= 0) {
                    throw new InvalidConsumerTypeException("Industrial connections need a sanctioned load above 0 kW");
                }
                yield new IndustrialConsumer(sanctionedLoadKw);
            }
            default -> throw new InvalidConsumerTypeException("Unknown connection type: " + type);
        };
    }
}
