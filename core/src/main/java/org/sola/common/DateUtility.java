package org.sola.common;

import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.GregorianCalendar;

/**
 * Date helpers used by the server code. Written for sola-core to replace SOLA's earlier class of the same name, part of which was under the LGPL.
 */
public final class DateUtility {

    private DateUtility() {
    }

    public static Date now() {
        return new Date();
    }

    /** True if both dates are empty, or both fall in the same second. */
    public static boolean areEqual(Date first, Date second) {
        if (first == null || second == null) {
            return first == second;
        }
        return Math.floorDiv(first.getTime(), 1000L) == Math.floorDiv(second.getTime(), 1000L);
    }

    /** Adds an amount of the given {@link Calendar} field, for example Calendar.HOUR. */
    public static Date addTime(Date base, int amount, int calendarField) {
        Calendar calendar = calendarFor(base);
        calendar.add(calendarField, amount);
        return calendar.getTime();
    }

    public static Date addDays(Date base, int days, boolean endOfDay) {
        Calendar calendar = calendarFor(base);
        calendar.add(Calendar.DATE, days);
        if (endOfDay) {
            setTime(calendar, 23, 59, 59, 999);
        }
        return calendar.getTime();
    }

    public static Date addDays(int days, boolean endOfDay) {
        return addDays(now(), days, endOfDay);
    }

    public static Date startOfDay(Date date) {
        Calendar calendar = calendarFor(date);
        setTime(calendar, 0, 0, 0, 0);
        return calendar.getTime();
    }

    /** The later date; an empty date is ignored. */
    public static Date maxDate(Date first, Date second) {
        if (first == null) {
            return second;
        }
        return second == null || first.getTime() > second.getTime() ? first : second;
    }

    /** End of a search period: 23:59 on the date, or a date far in the future if empty. */
    public static Date maximizeDate(Date date) {
        if (date == null) {
            return new GregorianCalendar(2500, Calendar.FEBRUARY, 1, 23, 59).getTime();
        }
        Calendar calendar = calendarFor(date);
        calendar.set(Calendar.HOUR_OF_DAY, 23);
        calendar.set(Calendar.MINUTE, 59);
        return calendar.getTime();
    }

    /** Start of a search period: 00:00 on the date, or a date far in the past if empty. */
    public static Date minimizeDate(Date date) {
        if (date == null) {
            return new GregorianCalendar(1, Calendar.FEBRUARY, 1, 0, 0).getTime();
        }
        Calendar calendar = calendarFor(date);
        calendar.set(Calendar.HOUR_OF_DAY, 0);
        calendar.set(Calendar.MINUTE, 0);
        return calendar.getTime();
    }

    public static String simpleFormat(String pattern) {
        return simpleFormat(now(), pattern);
    }

    public static String simpleFormat(Date date, String pattern) {
        return new SimpleDateFormat(pattern).format(date);
    }

    /** The date, or null if the text is empty or does not match the pattern. */
    public static Date convertToDate(String text, String pattern) {
        if (text == null || text.isEmpty() || pattern == null || pattern.isEmpty()) {
            return null;
        }
        try {
            return new SimpleDateFormat(pattern).parse(text);
        } catch (ParseException ex) {
            return null;
        }
    }

    private static Calendar calendarFor(Date date) {
        Calendar calendar = Calendar.getInstance();
        calendar.setTime(date);
        return calendar;
    }

    private static void setTime(Calendar calendar, int hour, int minute, int second, int milli) {
        calendar.set(Calendar.HOUR_OF_DAY, hour);
        calendar.set(Calendar.MINUTE, minute);
        calendar.set(Calendar.SECOND, second);
        calendar.set(Calendar.MILLISECOND, milli);
    }
}
