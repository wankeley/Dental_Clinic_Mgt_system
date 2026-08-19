/**
 * DentaFlow — Currency Utility
 * Ghana Cedis (GHS) formatting and parsing
 */
const Currency = (() => {
    /**
     * Format amount to Ghana Cedis with proper locale
     * @param {number|BigDecimal} amount - Amount to format
     * @returns {string} Formatted currency string (e.g., "₵1,250.00")
     */
    function format(amount) {
        if (!amount || isNaN(amount)) return '₵0.00';

        try {
            return new Intl.NumberFormat('en-GH', {
                style: 'currency',
                currency: 'GHS',
                minimumFractionDigits: 2,
                maximumFractionDigits: 2
            }).format(parseFloat(amount));
        } catch (e) {
            console.error('Currency formatting error:', e);
            return '₵' + parseFloat(amount).toFixed(2);
        }
    }

    /**
     * Parse currency string to number
     * @param {string} str - Currency string (e.g., "₵1,250.00")
     * @returns {number} Parsed numeric value
     */
    function parse(str) {
        if (!str || typeof str !== 'string') return 0;
        // Remove currency symbol and commas
        return parseFloat(str.replace(/[₵,\s]/g, '')) || 0;
    }

    /**
     * Get Ghana Cedis symbol
     * @returns {string} "₵"
     */
    function getSymbol() {
        return '₵';
    }

    /**
     * Format as currency with optional custom symbol
     * @param {number} amount
     * @param {string} symbol - Optional custom symbol, defaults to GHS
     * @returns {string}
     */
    function formatCustom(amount, symbol = 'GHS') {
        if (!amount || isNaN(amount)) return '₵0.00';

        const formatted = parseFloat(amount).toLocaleString('en-GH', {
            minimumFractionDigits: 2,
            maximumFractionDigits: 2
        });

        if (symbol === 'GHS') {
            return '₵' + formatted;
        }
        return symbol + ' ' + formatted;
    }

    /**
     * Get currency name and code
     * @returns {object}
     */
    function getCurrencyInfo() {
        return {
            code: 'GHS',
            name: 'Ghana Cedis',
            symbol: '₵',
            symbolPosition: 'prefix', // Currency symbol before amount
            decimalPlaces: 2
        };
    }

    /**
     * Convert from another currency to GHS (requires exchange rate)
     * @param {number} amount
     * @param {string} fromCurrency - Source currency code
     * @param {number} exchangeRate - Conversion rate
     * @returns {number} Amount in GHS
     */
    function convertTo(amount, fromCurrency, exchangeRate) {
        if (!exchangeRate || exchangeRate <= 0) {
            console.warn('Invalid exchange rate provided');
            return amount;
        }
        return parseFloat((amount * exchangeRate).toFixed(2));
    }

    return {
        format,
        parse,
        getSymbol,
        formatCustom,
        getCurrencyInfo,
        convertTo
    };
})();

// Usage examples:
// Currency.format(1250.50); // ₵1,250.50
// Currency.parse('₵1,250.50'); // 1250.50
// Currency.getSymbol(); // ₵
// Currency.getCurrencyInfo(); // { code: 'GHS', ... }