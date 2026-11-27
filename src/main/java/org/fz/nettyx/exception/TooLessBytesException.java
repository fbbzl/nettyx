package org.fz.nettyx.exception;

import lombok.AccessLevel;
import lombok.Getter;
import lombok.experimental.FieldDefaults;

/**
 * Reports that a buffer has fewer readable bytes than a value requires.
 *
 * @author fengbinbin
 * @version 1.0
 * @since 2021/10/20 16:42
 */

@Getter
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class TooLessBytesException extends RuntimeException {

    int expectLength;

    int provideLength;

    public TooLessBytesException(int expectLength, int provideLength)
    {
        super("bytes missing when doing deserialization, field expect bytes length is [" + expectLength
              + "] but the provided readable bytes length is [" + provideLength + "]");
        this.expectLength  = expectLength;
        this.provideLength = provideLength;
    }
}
