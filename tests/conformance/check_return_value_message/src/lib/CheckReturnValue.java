package lib;

import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;

/** Error Prone checks the results of the methods of a class with an annotation of this name, as grpc's and protobuf's. */
@Retention(RetentionPolicy.CLASS)
public @interface CheckReturnValue {
}
