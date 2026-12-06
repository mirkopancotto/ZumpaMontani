package Client;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;

import javax.imageio.ImageIO;

import Model.Card;

public class CardImageAtlas {
    private static final int[] CARD_X = {24, 169, 313, 458, 603, 747, 891, 1035, 1180, 1324};
    private static final int[] CARD_WIDTH = {113, 114, 113, 113, 113, 113, 113, 114, 113, 113};
    private static final int[] CARD_Y = {16, 271, 527, 783};
    private static final int CARD_HEIGHT = 225;

    private final BufferedImage deckSheet;
    private final BufferedImage balotelli;
    private final BufferedImage sanCarloAcutis;

    public CardImageAtlas() throws IOException {
        deckSheet = readImage("/Client/cards/deck.jpeg");
        balotelli = crop(readImage("/Client/cards/Balotelli.png"), 88, 78, 820, 1428);
        sanCarloAcutis = crop(readImage("/Client/cards/SanCarloAcutis.png"), 88, 78, 820, 1428);
    }

    public BufferedImage getFace(Card card) {
        if (card == null) {
            return null;
        }
        if (card.getValue() == 11) {
            if ("Balotelli".equals(card.getSuit())) {
                return balotelli;
            }
            if ("San Carlo Acutis".equals(card.getSuit())) {
                return sanCarloAcutis;
            }
            throw new IllegalArgumentException("Special card not recognized: " + card.getSuit());
        }
        if (card.getValue() < 1 || card.getValue() > 10) {
            throw new IllegalArgumentException("Card value must be between 1 and 10");
        }

        int row = suitRow(card.getSuit());
        int column = card.getValue() - 1;
        return crop(deckSheet, CARD_X[column], CARD_Y[row], CARD_WIDTH[column], CARD_HEIGHT);
    }

    public BufferedImage getBack() {
        return crop(deckSheet, 1467, 1038, 117, 226);
    }

    private int suitRow(String suit) {
        switch (suit) {
            case "Bastoni": return 0;
            case "Coppe": return 1;
            case "Denari": return 2;
            case "Spade": return 3;
            default: throw new IllegalArgumentException("Suit not recognized: " + suit);
        }
    }

    private static BufferedImage readImage(String resourcePath) throws IOException {
        try (InputStream input = CardImageAtlas.class.getResourceAsStream(resourcePath)) {
            if (input == null) {
                throw new IOException("Card image not found: " + resourcePath);
            }
            BufferedImage image = ImageIO.read(input);
            if (image == null) {
                throw new IOException("Unsupported card image: " + resourcePath);
            }
            return image;
        }
    }

    private static BufferedImage crop(BufferedImage source, int x, int y, int width, int height) {
        if (x < 0 || y < 0 || width <= 0 || height <= 0
                || x + width > source.getWidth() || y + height > source.getHeight()) {
            throw new IllegalArgumentException("Card crop is outside the source image");
        }
        return source.getSubimage(x, y, width, height);
    }
}
