#import "LegacyProtocol.h"
#import <arpa/inet.h>

BOOL PrivateIPv4(NSString *address) {
    struct in_addr parsed;
    if (![address isKindOfClass:NSString.class] || address.length > 15 ||
        inet_pton(AF_INET, address.UTF8String, &parsed) != 1) return NO;
    char canonical[INET_ADDRSTRLEN];
    if (!inet_ntop(AF_INET, &parsed, canonical, sizeof(canonical)) ||
        ![address isEqualToString:@(canonical)]) return NO;
    uint32_t ip = ntohl(parsed.s_addr);
    return (ip >> 24) == 10 || (ip >> 20) == 0xac1 || (ip >> 16) == 0xc0a8;
}

BOOL ValidToken(NSString *value, NSUInteger length) {
    if (![value isKindOfClass:NSString.class] || value.length != length) return NO;
    NSCharacterSet *valid = [NSCharacterSet characterSetWithCharactersInString:
        @"abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789_-"];
    return [value rangeOfCharacterFromSet:valid.invertedSet].location == NSNotFound;
}

NSString *NormalizedPin(NSString *value) {
    if (![value isKindOfClass:NSString.class]) return nil;
    NSString *hex = [[value stringByReplacingOccurrencesOfString:@":" withString:@""] lowercaseString];
    NSCharacterSet *valid = [NSCharacterSet characterSetWithCharactersInString:@"0123456789abcdef"];
    return hex.length == 64 && [hex rangeOfCharacterFromSet:valid.invertedSet].location == NSNotFound ? hex : nil;
}

NSString *StateSummary(NSDictionary *state) {
    if (![state isKindOfClass:NSDictionary.class] || ![state[@"protocol"] isEqual:@2]) return nil;
    NSDictionary *model = state[@"cockpitControls"];
    if ([model isKindOfClass:NSDictionary.class] && [model[@"mode"] isEqual:@"simulated"]) {
        if (![model[@"schema"] isEqual:@1] || ![model[@"controls"] isKindOfClass:NSArray.class]) return nil;
        NSString *volume = @"Unknown";
        for (id field in model[@"controls"]) {
            if ([field isKindOfClass:NSDictionary.class] && [field[@"id"] isEqual:@"volume"] &&
                [field[@"value"] isKindOfClass:NSNumber.class]) volume = [field[@"value"] stringValue];
        }
        NSString *reverse = [model[@"reverse"] isEqual:@"Active"] ? @"Engaged" :
                            [model[@"reverse"] isEqual:@"Inactive"] ? @"Inactive" : @"Unknown";
        return [NSString stringWithFormat:@"Simulated car\nVolume  %@\nReverse  %@", volume, reverse];
    }
    if (![state[@"connected"] isEqual:@YES]) return @"Companion online · Waiting for XT";
    BOOL fresh = [state[@"fresh"] isEqual:@YES] && [state[@"level"] isKindOfClass:NSNumber.class];
    return [NSString stringWithFormat:@"JXL connected\nVolume  %@", fresh ? state[@"level"] : @"Unknown"];
}
