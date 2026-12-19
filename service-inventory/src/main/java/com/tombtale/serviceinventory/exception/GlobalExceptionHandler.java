package com.tombtale.serviceinventory.exception;

import com.tombtale.commons.web.PlatformExceptionHandler;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * Inventory's domain exceptions, on top of the shared error contract (ADR 0015).
 */
@RestControllerAdvice
@SuppressWarnings({"PMD.TooManyMethods", "PMD.CouplingBetweenObjects"}) // one handler per domain exception
public class GlobalExceptionHandler extends PlatformExceptionHandler {

    private static final Logger LOG = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    /**
     * Each exception's message names what is missing.
     *
     * @param ex a template, set, icon, character, item, dealer or stand entry no row has
     * @return a 404 problem detail
     */
    @ExceptionHandler({
            ItemTemplateNotFoundException.class,
            ItemSetNotFoundException.class,
            IconNotFoundException.class,
            CharacterNotFoundException.class,
            ItemNotFoundException.class,
            DealerNotFoundException.class,
            StandEntryNotFoundException.class})
    public ProblemDetail handleNotFound(RuntimeException ex) {
        LOG.warn("Not found: {}", ex.getMessage());
        return problem(HttpStatus.NOT_FOUND, "Not Found", ex.getMessage());
    }

    /**
     * @param ex an equipped item named where a bag item must be
     * @return a 409 problem detail
     */
    @ExceptionHandler(ItemNotInBagException.class)
    public ProblemDetail handleItemNotInBag(ItemNotInBagException ex) {
        LOG.warn("Item not in the bag: {}", ex.getMessage());
        return problem(HttpStatus.CONFLICT, "Item Not In Bag", ex.getMessage());
    }

    /**
     * @param ex a trade while the character holds a dungeon lock
     * @return a 409 problem detail
     */
    @ExceptionHandler(CharacterInDungeonException.class)
    public ProblemDetail handleCharacterInDungeon(CharacterInDungeonException ex) {
        LOG.warn("Character in a dungeon: {}", ex.getMessage());
        return problem(HttpStatus.CONFLICT, "Character In Dungeon", ex.getMessage());
    }

    /**
     * @param ex a buy at a price the stand no longer asks
     * @return a 409 problem detail
     */
    @ExceptionHandler(PriceChangedException.class)
    public ProblemDetail handlePriceChanged(PriceChangedException ex) {
        LOG.warn("Price changed: {}", ex.getMessage());
        return problem(HttpStatus.CONFLICT, "Price Changed", ex.getMessage());
    }

    /**
     * @param ex a buy the character can't pay for
     * @return a 409 problem detail
     */
    @ExceptionHandler(NotEnoughCoinsException.class)
    public ProblemDetail handleNotEnoughCoins(NotEnoughCoinsException ex) {
        LOG.warn("Not enough coins: {}", ex.getMessage());
        return problem(HttpStatus.CONFLICT, "Not Enough Coins", ex.getMessage());
    }

    /**
     * @param ex an equip of an item above the character's level
     * @return a 409 problem detail
     */
    @ExceptionHandler(LevelTooLowException.class)
    public ProblemDetail handleLevelTooLow(LevelTooLowException ex) {
        LOG.warn("Level too low: {}", ex.getMessage());
        return problem(HttpStatus.CONFLICT, "Level Too Low", ex.getMessage());
    }

    /**
     * @param ex a slot that doesn't take the item's type
     * @return a 400 problem detail
     */
    @ExceptionHandler(WrongSlotException.class)
    public ProblemDetail handleWrongSlot(WrongSlotException ex) {
        LOG.warn("Wrong slot: {}", ex.getMessage());
        return problem(HttpStatus.BAD_REQUEST, "Wrong Slot", ex.getMessage());
    }

    /**
     * @param ex a cell past the bag's last one
     * @return a 400 problem detail
     */
    @ExceptionHandler(CellOutsideBagException.class)
    public ProblemDetail handleCellOutsideBag(CellOutsideBagException ex) {
        LOG.warn("Cell outside the bag: {}", ex.getMessage());
        return problem(HttpStatus.BAD_REQUEST, "Cell Outside Bag", ex.getMessage());
    }

    /**
     * @param ex the code that is taken
     * @return a 409 problem detail
     */
    @ExceptionHandler(DuplicateCodeException.class)
    public ProblemDetail handleDuplicateCode(DuplicateCodeException ex) {
        LOG.warn("Duplicate code: {}", ex.getMessage());
        return problem(HttpStatus.CONFLICT, "Duplicate Code", ex.getMessage());
    }

    /**
     * @param ex the set a template names
     * @return a 400 problem detail
     */
    @ExceptionHandler(UnknownItemSetException.class)
    public ProblemDetail handleUnknownItemSet(UnknownItemSetException ex) {
        LOG.warn("Unknown item set: {}", ex.getMessage());
        return problem(HttpStatus.BAD_REQUEST, "Unknown Item Set", ex.getMessage());
    }

    /**
     * @param ex the template a stand entry names
     * @return a 400 problem detail
     */
    @ExceptionHandler(UnknownItemTemplateException.class)
    public ProblemDetail handleUnknownItemTemplate(UnknownItemTemplateException ex) {
        LOG.warn("Unknown item template: {}", ex.getMessage());
        return problem(HttpStatus.BAD_REQUEST, "Unknown Item Template", ex.getMessage());
    }

    /**
     * @param ex a retired dealer named for a stand entry
     * @return a 409 problem detail
     */
    @ExceptionHandler(RetiredDealerException.class)
    public ProblemDetail handleRetiredDealer(RetiredDealerException ex) {
        LOG.warn("Retired dealer: {}", ex.getMessage());
        return problem(HttpStatus.CONFLICT, "Dealer Retired", ex.getMessage());
    }

    /**
     * @param ex a retired template named for a stand
     * @return a 409 problem detail
     */
    @ExceptionHandler(RetiredTemplateException.class)
    public ProblemDetail handleRetiredTemplate(RetiredTemplateException ex) {
        LOG.warn("Retired template: {}", ex.getMessage());
        return problem(HttpStatus.CONFLICT, "Template Retired", ex.getMessage());
    }

    /**
     * @param ex a custom stand entry while the setting is off
     * @return a 403 problem detail
     */
    @ExceptionHandler(CustomStandItemsDisabledException.class)
    public ProblemDetail handleCustomStandItemsDisabled(CustomStandItemsDisabledException ex) {
        LOG.warn("Custom stand items disabled: {}", ex.getMessage());
        return problem(HttpStatus.FORBIDDEN, "Custom Stand Items Disabled", ex.getMessage());
    }

    /**
     * @param ex the stat name inventory does not know
     * @return a 400 problem detail
     */
    @ExceptionHandler(UnknownStatException.class)
    public ProblemDetail handleUnknownStat(UnknownStatException ex) {
        LOG.warn("Unknown stat: {}", ex.getMessage());
        return problem(HttpStatus.BAD_REQUEST, "Unknown Stat", ex.getMessage());
    }

    /**
     * @param ex a weapon type that does not fit the item type
     * @return a 400 problem detail
     */
    @ExceptionHandler(WrongWeaponTypeException.class)
    public ProblemDetail handleWrongWeaponType(WrongWeaponTypeException ex) {
        LOG.warn("Wrong weapon type: {}", ex.getMessage());
        return problem(HttpStatus.BAD_REQUEST, "Wrong Weapon Type", ex.getMessage());
    }

    /**
     * @param ex a gray amulet or ring named for a stand
     * @return a 400 problem detail
     */
    @ExceptionHandler(GrayJewelryException.class)
    public ProblemDetail handleGrayJewelry(GrayJewelryException ex) {
        LOG.warn("Gray jewelry: {}", ex.getMessage());
        return problem(HttpStatus.BAD_REQUEST, "Gray Jewelry", ex.getMessage());
    }

    /**
     * @param ex a custom bonus with more or fewer lines than its rarity rolls
     * @return a 400 problem detail
     */
    @ExceptionHandler(WrongBonusCountException.class)
    public ProblemDetail handleWrongBonusCount(WrongBonusCountException ex) {
        LOG.warn("Wrong bonus count: {}", ex.getMessage());
        return problem(HttpStatus.BAD_REQUEST, "Wrong Bonus Count", ex.getMessage());
    }

    /**
     * @param ex the icon hash a template names
     * @return a 400 problem detail
     */
    @ExceptionHandler(UnknownIconException.class)
    public ProblemDetail handleUnknownIcon(UnknownIconException ex) {
        LOG.warn("Unknown icon: {}", ex.getMessage());
        return problem(HttpStatus.BAD_REQUEST, "Unknown Icon", ex.getMessage());
    }

    /**
     * @param ex an upload that is neither PNG nor WebP
     * @return a 415 problem detail
     */
    @ExceptionHandler(UnsupportedIconException.class)
    public ProblemDetail handleUnsupportedIcon(UnsupportedIconException ex) {
        LOG.warn("Unsupported icon: {}", ex.getMessage());
        return problem(HttpStatus.UNSUPPORTED_MEDIA_TYPE, "Unsupported Icon", ex.getMessage());
    }

    /**
     * @param ex an upload over the limit
     * @return a 413 problem detail
     */
    @ExceptionHandler(IconTooLargeException.class)
    public ProblemDetail handleIconTooLarge(IconTooLargeException ex) {
        LOG.warn("Icon too large: {}", ex.getMessage());
        return problem(HttpStatus.CONTENT_TOO_LARGE, "Icon Too Large", ex.getMessage());
    }
}
