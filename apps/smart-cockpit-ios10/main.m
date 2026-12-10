#import <UIKit/UIKit.h>
#import "LegacyClient.h"

@interface CockpitScreen : UIViewController
@end
@implementation CockpitScreen {
    LegacyClient *_client;
    UILabel *_reading;
    UITextField *_ip, *_pin, *_code;
    UIStackView *_form;
    NSTimer *_timer;
}
- (UITextField *)field:(NSString *)label {
    UITextField *f=[UITextField new]; f.placeholder=label; f.accessibilityLabel=label;
    f.autocorrectionType=UITextAutocorrectionTypeNo; f.autocapitalizationType=UITextAutocapitalizationTypeNone;
    f.borderStyle=UITextBorderStyleRoundedRect;
    [f.heightAnchor constraintEqualToConstant:48].active=YES;
    return f;
}
- (void)viewDidLoad {
    [super viewDidLoad];
    self.view.backgroundColor=[UIColor colorWithWhite:0.10 alpha:1];
    _client=[LegacyClient new];
    UIScrollView *scroll=[UIScrollView new]; scroll.frame=self.view.bounds;
    scroll.autoresizingMask=UIViewAutoresizingFlexibleWidth|UIViewAutoresizingFlexibleHeight;
    [self.view addSubview:scroll];
    UILabel *title=[UILabel new]; title.text=@"Smart Cockpit"; title.textColor=UIColor.whiteColor;
    title.font=[UIFont boldSystemFontOfSize:36];
    _reading=[UILabel new]; _reading.numberOfLines=0; _reading.textColor=UIColor.whiteColor;
    _reading.font=[UIFont systemFontOfSize:24];
    _reading.text=_client.paired ? @"Connecting…" : @"Enter the pairing details shown on Companion.";
    _ip=[self field:@"Private IPv4 address"]; _ip.keyboardType=UIKeyboardTypeDecimalPad;
    _pin=[self field:@"Certificate SHA-256 fingerprint"]; _code=[self field:@"One-time enrollment code"];
    _code.secureTextEntry=YES;
    UIButton *connect=[UIButton buttonWithType:UIButtonTypeSystem]; [connect setTitle:@"Review pairing" forState:UIControlStateNormal];
    [connect.heightAnchor constraintEqualToConstant:56].active=YES;
    [connect addTarget:self action:@selector(confirm) forControlEvents:UIControlEventTouchUpInside];
    _form=[[UIStackView alloc] initWithArrangedSubviews:@[_ip,_pin,_code,connect]];
    _form.axis=UILayoutConstraintAxisVertical; _form.spacing=12; _form.hidden=_client.paired;
    UIStackView *body=[[UIStackView alloc] initWithArrangedSubviews:@[title,_reading,_form]];
    body.spacing=24; body.axis=UILayoutConstraintAxisVertical; body.translatesAutoresizingMaskIntoConstraints=NO;
    [scroll addSubview:body];
    [NSLayoutConstraint activateConstraints:@[
        [body.leadingAnchor constraintEqualToAnchor:scroll.leadingAnchor constant:32],
        [body.topAnchor constraintEqualToAnchor:scroll.topAnchor constant:44],
        [body.widthAnchor constraintEqualToAnchor:scroll.widthAnchor constant:-64],
        [body.bottomAnchor constraintEqualToAnchor:scroll.bottomAnchor constant:-24]
    ]];
    __weak CockpitScreen *weakSelf=self;
    _client.display=^(NSString *text){
        CockpitScreen *screen=weakSelf;
        if (!screen) return;
        screen->_reading.text=text; screen->_form.hidden=screen->_client.paired;
        if(screen->_client.paired) screen->_code.text=@"";
    };
    [NSNotificationCenter.defaultCenter addObserver:self selector:@selector(active) name:UIApplicationDidBecomeActiveNotification object:nil];
    [NSNotificationCenter.defaultCenter addObserver:self selector:@selector(inactive) name:UIApplicationWillResignActiveNotification object:nil];
}
- (void)confirm {
    [self.view endEditing:YES];
    UIAlertController *alert=[UIAlertController alertControllerWithTitle:@"Trust this Companion?"
        message:[NSString stringWithFormat:@"Confirm you are parked and this address and fingerprint match Companion.\n%@\n%@",_ip.text,_pin.text]
        preferredStyle:UIAlertControllerStyleAlert];
    [alert addAction:[UIAlertAction actionWithTitle:@"Cancel" style:UIAlertActionStyleCancel handler:nil]];
    [alert addAction:[UIAlertAction actionWithTitle:@"Pair" style:UIAlertActionStyleDefault handler:^(UIAlertAction *action){
        if ([self->_client startPairing:self->_ip.text fingerprint:self->_pin.text code:self->_code.text])
            self->_reading.text=@"Checking Companion identity…";
        else self->_reading.text=@"Pairing unavailable. Check all three fields and saved trust.";
    }]];
    [self presentViewController:alert animated:YES completion:nil];
}
- (void)active {
    [_timer invalidate];
    __weak CockpitScreen *weakSelf=self;
    _timer=[NSTimer scheduledTimerWithTimeInterval:3 repeats:YES block:^(NSTimer *timer){
        CockpitScreen *screen=weakSelf;
        if (screen && screen->_client.paired) [screen->_client refresh];
    }];
    if (_client.paired) [_client refresh];
}
- (void)inactive {
    [_timer invalidate]; _timer=nil; [_client pause];
    _reading.text=_client.paired ? @"State unavailable · Paused" : @"Ready to pair";
}
@end

@interface AppDelegate : UIResponder <UIApplicationDelegate>
@property(nonatomic,strong) UIWindow *window;
@end
@implementation AppDelegate
- (BOOL)application:(UIApplication *)app didFinishLaunchingWithOptions:(NSDictionary *)options {
    self.window=[[UIWindow alloc] initWithFrame:UIScreen.mainScreen.bounds];
    self.window.rootViewController=[CockpitScreen new]; [self.window makeKeyAndVisible]; return YES;
}
@end

int main(int argc,char **argv) {
    @autoreleasepool { return UIApplicationMain(argc,argv,nil,NSStringFromClass(AppDelegate.class)); }
}
